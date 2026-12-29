package com.gridweaver.backend.Service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Service.NodeCommandDispatcher.ActiveCommandSnapshot;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.model.BatteryMetrics;
import com.gridweaver.backend.model.BatteryTransitionContext;
import com.gridweaver.backend.model.BatteryTransitionResult;
import com.gridweaver.backend.statemachine.action.BatteryTransitionAction;
import com.gridweaver.backend.statemachine.action.BatteryTransitionAction.ActionResult;
import com.gridweaver.backend.statemachine.action.ChargingAction;
import com.gridweaver.backend.statemachine.action.DischargingAction;
import com.gridweaver.backend.statemachine.config.BatteryStateMachineConfig;
import com.gridweaver.backend.statemachine.config.BatteryStateMachineConfig.TransitionDefinition;
import com.gridweaver.backend.statemachine.guard.BatteryTransitionGuard;
import com.gridweaver.backend.statemachine.guard.BatteryTransitionGuard.GuardDecision;
import com.gridweaver.backend.statemachine.guard.ChargingGuard;
import com.gridweaver.backend.statemachine.guard.DischargingGuard;
import com.gridweaver.backend.statemachine.listener.BatteryStateMachineListener;

@Service
public class BatteryStateMachineService {

    private static final Logger log = LoggerFactory.getLogger(BatteryStateMachineService.class);

    private final BatteryStateMachineConfig stateMachineConfig;
    private final BatteryStateMachineListener listener;
    private final GridZoneAggregationService aggregationService;
    private final DeviceCommandService deviceCommandService;
    private final ControlCommandPersistenceService persistenceService;
    private final BatteryNodeRepository batteryNodeRepository;
    private final ChargingGuard chargingGuard;
    private final DischargingGuard dischargingGuard;
    private final ChargingAction chargingAction;
    private final DischargingAction dischargingAction;
    private final GridBalancingProperties properties;

    private final ReentrantLock[] lockStripes;
    private final ConcurrentHashMap<UUID, BatteryState> logicalStates = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Instant> desiredMismatchSince = new ConcurrentHashMap<>();
    private final Set<UUID> transitionsInFlight = ConcurrentHashMap.newKeySet();

    public BatteryStateMachineService(
            BatteryStateMachineConfig stateMachineConfig,
            BatteryStateMachineListener listener,
            GridZoneAggregationService aggregationService,
            DeviceCommandService deviceCommandService,
            ControlCommandPersistenceService persistenceService,
            BatteryNodeRepository batteryNodeRepository,
            ChargingGuard chargingGuard,
            DischargingGuard dischargingGuard,
            ChargingAction chargingAction,
            DischargingAction dischargingAction,
            GridBalancingProperties properties) {
        this.stateMachineConfig = stateMachineConfig;
        this.listener = listener;
        this.aggregationService = aggregationService;
        this.deviceCommandService = deviceCommandService;
        this.persistenceService = persistenceService;
        this.batteryNodeRepository = batteryNodeRepository;
        this.chargingGuard = chargingGuard;
        this.dischargingGuard = dischargingGuard;
        this.chargingAction = chargingAction;
        this.dischargingAction = dischargingAction;
        this.properties = properties;

        int stripeCount = Math.max(16, properties.getLockStripes());
        this.lockStripes = new ReentrantLock[stripeCount];
        for (int i = 0; i < stripeCount; i++) {
            this.lockStripes[i] = new ReentrantLock();
        }
    }

    public BatteryTransitionResult sendEvent(
            UUID deviceId,
            BatteryEvent event,
            double requestedPowerKw,
            String reason) {
        if (deviceId == null || event == null) {
            return BatteryTransitionResult.rejected(deviceId, null, event, "deviceId and event are required");
        }

        Instant now = Instant.now();
        ReentrantLock stripe = lockFor(deviceId);

        BatteryMetrics metrics;
        BatteryState currentState;
        BatteryState targetState;
        BatteryTransitionAction actionToRun;
        BatteryTransitionContext context;
        boolean powerAdjustment = false;
        CommandType commandTypeToSupersede = null;

        stripe.lock();
        try {
            metrics = resolveMetrics(deviceId);
            if (metrics == null) {
                return BatteryTransitionResult.rejected(deviceId, null, event, "Battery node not found");
            }
            currentState = logicalStates.getOrDefault(deviceId, metrics.currentState());

            if (!transitionsInFlight.add(deviceId)) {
                return BatteryTransitionResult.rejected(
                        deviceId, currentState, event, "Another transition is already in progress for this battery");
            }

            boolean authenticated = deviceCommandService.isDeviceConnected(deviceId);
            Optional<ActiveCommandSnapshot> activeOpt = deviceCommandService.getActiveCommand(deviceId);

            // Power target adjustment without unnecessary IDLE transition when already charging/discharging.
            if (isPowerTargetAdjustment(currentState, event)) {
                powerAdjustment = true;
                commandTypeToSupersede = (event == BatteryEvent.CHARGE_REQUEST)
                        ? CommandType.CHARGE
                        : CommandType.DISCHARGE;
                boolean conflicting = activeOpt.isPresent() && activeOpt.get().commandType() != commandTypeToSupersede;
                context = new BatteryTransitionContext(
                        deviceId, currentState, event, metrics, requestedPowerKw, reason, conflicting, authenticated, now);
                BatteryTransitionGuard guard = (event == BatteryEvent.CHARGE_REQUEST) ? chargingGuard : dischargingGuard;
                GuardDecision decision = guard.evaluate(context);
                if (!decision.allowed()) {
                    transitionsInFlight.remove(deviceId);
                    stripe.unlock();
                    listener.onTransitionRejected(deviceId, currentState, event, decision.reason());
                    return BatteryTransitionResult.rejected(deviceId, currentState, event, decision.reason());
                }
                targetState = currentState;
                actionToRun = (event == BatteryEvent.CHARGE_REQUEST) ? chargingAction : dischargingAction;
            } else {
                Optional<TransitionDefinition> transitionOpt = stateMachineConfig.findTransition(currentState, event);
                if (transitionOpt.isEmpty()) {
                    transitionsInFlight.remove(deviceId);
                    stripe.unlock();
                    String rejectMsg = "Unsupported transition: " + currentState + " --(" + event + ")--> ?";
                    listener.onTransitionRejected(deviceId, currentState, event, rejectMsg);
                    return BatteryTransitionResult.rejected(deviceId, currentState, event, rejectMsg);
                }

                TransitionDefinition transition = transitionOpt.get();
                boolean conflicting = activeOpt.isPresent()
                        && event != BatteryEvent.FAULT_DETECTED
                        && event != BatteryEvent.STOP_REQUEST
                        && event != BatteryEvent.BATTERY_FULL
                        && event != BatteryEvent.BATTERY_LOW;
                context = new BatteryTransitionContext(
                        deviceId, currentState, event, metrics, requestedPowerKw, reason, conflicting, authenticated, now);

                if (transition.guard() != null) {
                    GuardDecision decision = transition.guard().evaluate(context);
                    if (!decision.allowed()) {
                        transitionsInFlight.remove(deviceId);
                        stripe.unlock();
                        listener.onTransitionRejected(deviceId, currentState, event, decision.reason());
                        return BatteryTransitionResult.rejected(deviceId, currentState, event, decision.reason());
                    }
                }
                targetState = transition.target();
                actionToRun = transition.action();
                if (event == BatteryEvent.FAULT_DETECTED) {
                    // Publish FAULT before dispatching emergency STOP so concurrent readers see FAULT immediately.
                    logicalStates.put(deviceId, BatteryState.FAULT);
                    desiredMismatchSince.remove(deviceId);
                }
            }
        } finally {
            if (stripe.isHeldByCurrentThread()) {
                stripe.unlock();
            }
        }

        ActionResult actionResult;
        try {
            if (powerAdjustment && commandTypeToSupersede != null) {
                deviceCommandService.cancelActiveCommand(
                        deviceId,
                        "Superseded by updated " + commandTypeToSupersede.name() + " targetPower");
            }
            actionResult = actionToRun.execute(context);
        } finally {
            stripe.lock();
            try {
                transitionsInFlight.remove(deviceId);
            } finally {
                stripe.unlock();
            }
        }

        if (!actionResult.succeeded()) {
            listener.onTransitionRejected(deviceId, currentState, event, actionResult.message());
            return BatteryTransitionResult.rejected(deviceId, currentState, event, actionResult.message());
        }

        stripe.lock();
        try {
            if (event == BatteryEvent.FAULT_DETECTED) {
                logicalStates.put(deviceId, BatteryState.FAULT);
                desiredMismatchSince.remove(deviceId);
            } else if (event == BatteryEvent.FAULT_CLEARED) {
                logicalStates.put(deviceId, BatteryState.IDLE);
                desiredMismatchSince.remove(deviceId);
            } else if (!powerAdjustment) {
                // Do not overwrite currentState until confirmed telemetry arrives.
                desiredMismatchSince.putIfAbsent(deviceId, now);
            }
        } finally {
            stripe.unlock();
        }

        listener.onTransitionRequested(deviceId, currentState, targetState, event, actionResult.commandId(), reason);
        return new BatteryTransitionResult(
                deviceId, currentState, targetState, event, true, actionResult.commandId(), actionResult.message());
    }

    public void syncConfirmedState(UUID deviceId, BatteryState confirmedState, BatteryState desiredState) {
        if (deviceId == null || confirmedState == null) {
            return;
        }
        logicalStates.put(deviceId, confirmedState);
        if (desiredState == null || confirmedState == desiredState) {
            desiredMismatchSince.remove(deviceId);
        } else {
            desiredMismatchSince.putIfAbsent(deviceId, Instant.now());
        }
    }

    public BatteryState getLogicalState(UUID deviceId) {
        BatteryState state = logicalStates.get(deviceId);
        if (state != null) {
            return state;
        }
        return aggregationService.getBatteryMetrics(deviceId)
                .map(BatteryMetrics::currentState)
                .orElse(BatteryState.IDLE);
    }

    public void reconcileMismatchedStates(Instant now) {
        if (desiredMismatchSince.isEmpty()) {
            return;
        }
        long timeoutMs = properties.getReconciliationTimeoutMs();
        for (Map.Entry<UUID, Instant> entry : Set.copyOf(desiredMismatchSince.entrySet())) {
            UUID deviceId = entry.getKey();
            Instant mismatchStart = entry.getValue();
            if (!now.isAfter(mismatchStart.plusMillis(timeoutMs))) {
                continue;
            }
            if (deviceCommandService.hasActiveCommand(deviceId)) {
                continue;
            }

            Optional<BatteryMetrics> metricsOpt = aggregationService.getBatteryMetrics(deviceId);
            if (metricsOpt.isEmpty()) {
                desiredMismatchSince.remove(deviceId);
                continue;
            }
            BatteryMetrics metrics = metricsOpt.get();
            if (metrics.currentState() == metrics.desiredState()) {
                desiredMismatchSince.remove(deviceId);
                continue;
            }

            log.warn("Reconciling battery {} state mismatch: currentState={}, desiredState={} exceeded {}ms",
                    deviceId, metrics.currentState(), metrics.desiredState(), timeoutMs);
            desiredMismatchSince.remove(deviceId);
            persistenceService.updateBatteryDesiredState(deviceId, metrics.currentState());
            aggregationService.markBatteryDesiredState(deviceId, metrics.currentState());
            if (metrics.zoneId() != null) {
                aggregationService.markZoneDirty(metrics.zoneId());
            }
        }
    }

    public void clearRuntimeState() {
        logicalStates.clear();
        desiredMismatchSince.clear();
        transitionsInFlight.clear();
    }

    private BatteryMetrics resolveMetrics(UUID deviceId) {
        Optional<BatteryMetrics> cached = aggregationService.getBatteryMetrics(deviceId);
        if (cached.isPresent()) {
            return cached.get();
        }
        Optional<BatteryNode> entityOpt = batteryNodeRepository.findById(deviceId);
        if (entityOpt.isEmpty()) {
            return null;
        }
        BatteryNode node = entityOpt.get();
        boolean online = deviceCommandService.isDeviceConnected(deviceId);
        boolean healthy = node.getCurrentState() != BatteryState.FAULT;
        return BatteryMetrics.fromEntity(node, online, healthy, null, node.getLastSeenAt(), properties);
    }

    private ReentrantLock lockFor(UUID deviceId) {
        int index = Math.floorMod(deviceId.hashCode(), lockStripes.length);
        return lockStripes[index];
    }

    private static boolean isPowerTargetAdjustment(BatteryState currentState, BatteryEvent event) {
        return (currentState == BatteryState.CHARGING && event == BatteryEvent.CHARGE_REQUEST)
                || (currentState == BatteryState.DISCHARGING && event == BatteryEvent.DISCHARGE_REQUEST);
    }
}
