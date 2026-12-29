package com.gridweaver.backend.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Service.NodeCommandDispatcher.ActiveCommandSnapshot;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.model.BalancingResult;
import com.gridweaver.backend.model.BalancingResult.BalancingMode;
import com.gridweaver.backend.model.BatteryMetrics;
import com.gridweaver.backend.model.BatteryPowerAllocation;
import com.gridweaver.backend.model.BatteryTransitionResult;
import com.gridweaver.backend.model.ZoneSnapshot;

@Service
public class GridBalancingService {

    private final GridZoneAggregationService aggregationService;
    private final BatteryStateMachineService stateMachineService;
    private final DeviceCommandService deviceCommandService;
    private final GridBalancingProperties properties;
    private final ConcurrentHashMap<UUID, ReentrantLock> zoneEvalLocks = new ConcurrentHashMap<>();

    public GridBalancingService(
            GridZoneAggregationService aggregationService,
            BatteryStateMachineService stateMachineService,
            DeviceCommandService deviceCommandService,
            GridBalancingProperties properties) {
        this.aggregationService = aggregationService;
        this.stateMachineService = stateMachineService;
        this.deviceCommandService = deviceCommandService;
        this.properties = properties;
    }

    public Optional<BalancingResult> evaluateZone(UUID zoneId) {
        if (zoneId == null) {
            return Optional.empty();
        }
        ReentrantLock zoneLock = zoneEvalLocks.computeIfAbsent(zoneId, ignored -> new ReentrantLock());
        if (!zoneLock.tryLock()) {
            aggregationService.markZoneDirty(zoneId);
            return Optional.empty();
        }
        try {
            return evaluateZoneLocked(zoneId);
        } finally {
            zoneLock.unlock();
        }
    }

    private Optional<BalancingResult> evaluateZoneLocked(UUID zoneId) {
        Optional<ZoneSnapshot> snapshotOpt = aggregationService.getZoneSnapshot(zoneId);
        if (snapshotOpt.isEmpty()) {
            return Optional.empty();
        }

        ZoneSnapshot snapshot = snapshotOpt.get();
        Instant now = Instant.now();
        double preBatteryBalance = snapshot.preBatteryPowerBalance();
        double absBalance = Math.abs(preBatteryBalance);
        List<BatteryMetrics> batteries = aggregationService.getZoneBatteries(zoneId);

        boolean peakLoadDischarge = isPeakLoadRuleTriggered(snapshot);
        if (absBalance <= properties.getStopThresholdKw() && !peakLoadDischarge) {
            return Optional.of(stopUnnecessaryOperations(zoneId, snapshot, batteries, preBatteryBalance, now));
        }

        if (preBatteryBalance >= properties.getChargingActivationThresholdKw()) {
            return Optional.of(balanceDirection(
                    zoneId, snapshot, batteries, preBatteryBalance,
                    true, preBatteryBalance, now));
        }

        if (preBatteryBalance <= -properties.getDischargingActivationThresholdKw() || peakLoadDischarge) {
            double requiredDischarge = Math.max(0.0, -preBatteryBalance);
            return Optional.of(balanceDirection(
                    zoneId, snapshot, batteries, preBatteryBalance,
                    false, requiredDischarge, now));
        }

        // Hysteresis deadband: do not start idle batteries or stop running ones.
        return Optional.of(new BalancingResult(
                zoneId,
                BalancingMode.DEADBAND_HOLD,
                preBatteryBalance,
                snapshot.netPowerBalance(),
                0.0,
                Math.max(0.0, preBatteryBalance),
                Math.max(0.0, -preBatteryBalance),
                List.of(),
                0,
                now));
    }

    private BalancingResult stopUnnecessaryOperations(
            UUID zoneId,
            ZoneSnapshot snapshot,
            List<BatteryMetrics> batteries,
            double preBatteryBalance,
            Instant now) {
        List<BatteryPowerAllocation> allocations = new ArrayList<>();
        int rejected = 0;

        for (BatteryMetrics battery : batteries) {
            if (!battery.online() || battery.currentState() == BatteryState.FAULT) {
                continue;
            }
            Optional<ActiveCommandSnapshot> activeOpt = deviceCommandService.getActiveCommand(battery.deviceId());
            boolean activeChargeOrDischarge = activeOpt.isPresent()
                    && (activeOpt.get().commandType() == CommandType.CHARGE
                            || activeOpt.get().commandType() == CommandType.DISCHARGE);
            boolean running = battery.currentState() == BatteryState.CHARGING
                    || battery.currentState() == BatteryState.DISCHARGING;
            if (!running && !activeChargeOrDischarge) {
                continue;
            }

            String reason = "Grid balanced within stop threshold";
            BatteryTransitionResult res = stateMachineService.sendEvent(
                    battery.deviceId(), BatteryEvent.STOP_REQUEST, 0.0, reason);
            if (res.accepted()) {
                allocations.add(new BatteryPowerAllocation(
                        battery.deviceId(), CommandType.STOP, 0.0, battery.socPct(), reason));
            } else {
                rejected++;
            }
        }

        return new BalancingResult(
                zoneId,
                BalancingMode.BALANCED_STOP,
                preBatteryBalance,
                snapshot.netPowerBalance(),
                0.0,
                Math.max(0.0, preBatteryBalance),
                Math.max(0.0, -preBatteryBalance),
                allocations,
                rejected,
                now);
    }

    private BalancingResult balanceDirection(
            UUID zoneId,
            ZoneSnapshot snapshot,
            List<BatteryMetrics> batteries,
            double preBatteryBalance,
            boolean chargingMode,
            double requiredPowerKw,
            Instant now) {
        BatteryState targetState = chargingMode ? BatteryState.CHARGING : BatteryState.DISCHARGING;
        BatteryState oppositeState = chargingMode ? BatteryState.DISCHARGING : BatteryState.CHARGING;
        CommandType targetCommand = chargingMode ? CommandType.CHARGE : CommandType.DISCHARGE;
        CommandType oppositeCommand = chargingMode ? CommandType.DISCHARGE : CommandType.CHARGE;
        BatteryEvent targetEvent = chargingMode ? BatteryEvent.CHARGE_REQUEST : BatteryEvent.DISCHARGE_REQUEST;
        BalancingMode mode = chargingMode ? BalancingMode.SURPLUS_CHARGING : BalancingMode.DEFICIT_DISCHARGING;

        List<BatteryPowerAllocation> allocations = new ArrayList<>();
        Set<UUID> reversingIds = new HashSet<>();
        Map<UUID, Double> committedPower = new HashMap<>();
        double totalCommitted = 0.0;
        int rejected = 0;

        for (BatteryMetrics battery : batteries) {
            if (!battery.online() || !battery.enabled() || battery.currentState() == BatteryState.FAULT) {
                continue;
            }

            Optional<ActiveCommandSnapshot> activeOpt = deviceCommandService.getActiveCommand(battery.deviceId());
            boolean hasOppositeActive = activeOpt.isPresent() && activeOpt.get().commandType() == oppositeCommand;
            boolean hasStopActive = activeOpt.isPresent() && activeOpt.get().commandType() == CommandType.STOP;
            boolean inOppositeState = battery.currentState() == oppositeState;

            if (inOppositeState || hasOppositeActive) {
                reversingIds.add(battery.deviceId());
                if (!hasStopActive) {
                    String stopReason = "Stopping opposite operation before switching to " + targetState.name();
                    BatteryTransitionResult stopRes = stateMachineService.sendEvent(
                            battery.deviceId(), BatteryEvent.STOP_REQUEST, 0.0, stopReason);
                    if (stopRes.accepted()) {
                        allocations.add(new BatteryPowerAllocation(
                                battery.deviceId(), CommandType.STOP, 0.0, battery.socPct(), stopReason));
                    } else {
                        rejected++;
                    }
                }
                continue;
            }

            if (hasStopActive) {
                reversingIds.add(battery.deviceId());
                continue;
            }

            double currentCommitted = computeCommittedPower(battery, activeOpt.orElse(null), targetCommand, targetState);
            if (currentCommitted > 0.0) {
                committedPower.put(battery.deviceId(), currentCommitted);
                totalCommitted += currentCommitted;
            }
        }

        double tolerance = properties.getPowerAdjustmentToleranceKw();
        double deltaNeeded = requiredPowerKw - totalCommitted;
        double allocatedTotal = totalCommitted;

        if (deltaNeeded > tolerance) {
            List<BatteryMetrics> eligible = new ArrayList<>();
            long controlIntervalMs = properties.getControlIntervalMs();
            for (BatteryMetrics battery : batteries) {
                if (reversingIds.contains(battery.deviceId())
                        || (battery.currentState() == BatteryState.IDLE
                                && deviceCommandService.hasActiveCommand(battery.deviceId()))
                        || !isEligibleForAllocation(battery, targetState, chargingMode, now, controlIntervalMs)) {
                    continue;
                }
                eligible.add(battery);
            }

            Comparator<BatteryMetrics> comparator = chargingMode
                    ? Comparator.comparingDouble(BatteryMetrics::socPct)
                    : Comparator.comparingDouble(BatteryMetrics::socPct).reversed();
            eligible.sort(comparator.thenComparing(BatteryMetrics::deviceId));

            double remaining = deltaNeeded;
            for (BatteryMetrics battery : eligible) {
                if (remaining <= tolerance) {
                    break;
                }
                double maxAvailable = chargingMode
                        ? battery.availableChargingPowerKw(controlIntervalMs)
                        : battery.availableDischargingPowerKw(controlIntervalMs);
                double alreadyAssigned = committedPower.getOrDefault(battery.deviceId(), 0.0);
                double headroom = maxAvailable - alreadyAssigned;
                if (headroom <= tolerance) {
                    continue;
                }
                double additional = Math.min(remaining, headroom);
                double absoluteTarget = alreadyAssigned + additional;
                String reason = (chargingMode ? "Grid surplus allocation (" : "Grid deficit allocation (")
                        + String.format("%.2f kW required)", requiredPowerKw);

                BatteryTransitionResult res = stateMachineService.sendEvent(
                        battery.deviceId(), targetEvent, absoluteTarget, reason);
                if (res.accepted()) {
                    allocations.add(new BatteryPowerAllocation(
                            battery.deviceId(), targetCommand, absoluteTarget, battery.socPct(), reason));
                    remaining -= additional;
                    allocatedTotal += additional;
                } else {
                    rejected++;
                }
            }
        } else if (-deltaNeeded > tolerance) {
            // Scale down excess same-direction battery power starting from lowest-priority active battery.
            double excessToTrim = -deltaNeeded;
            List<BatteryMetrics> activeList = batteries.stream()
                    .filter(b -> committedPower.getOrDefault(b.deviceId(), 0.0) > 0.0)
                    .sorted(chargingMode
                            ? Comparator.comparingDouble(BatteryMetrics::socPct).reversed().thenComparing(BatteryMetrics::deviceId)
                            : Comparator.comparingDouble(BatteryMetrics::socPct).thenComparing(BatteryMetrics::deviceId))
                    .toList();

            for (BatteryMetrics battery : activeList) {
                if (excessToTrim <= tolerance) {
                    break;
                }
                double currentAssigned = committedPower.get(battery.deviceId());
                double trim = Math.min(excessToTrim, currentAssigned);
                double newTarget = currentAssigned - trim;
                if (newTarget <= tolerance) {
                    String reason = "Trimming excess " + targetState.name().toLowerCase() + " power";
                    BatteryTransitionResult res = stateMachineService.sendEvent(
                            battery.deviceId(), BatteryEvent.STOP_REQUEST, 0.0, reason);
                    if (res.accepted()) {
                        allocations.add(new BatteryPowerAllocation(
                                battery.deviceId(), CommandType.STOP, 0.0, battery.socPct(), reason));
                        excessToTrim -= currentAssigned;
                        allocatedTotal = Math.max(0.0, allocatedTotal - currentAssigned);
                    } else {
                        rejected++;
                    }
                } else {
                    String reason = "Adjusting absolute " + targetCommand.name() + " target power";
                    BatteryTransitionResult res = stateMachineService.sendEvent(
                            battery.deviceId(), targetEvent, newTarget, reason);
                    if (res.accepted()) {
                        allocations.add(new BatteryPowerAllocation(
                                battery.deviceId(), targetCommand, newTarget, battery.socPct(), reason));
                        excessToTrim -= trim;
                        allocatedTotal = Math.max(0.0, allocatedTotal - trim);
                    } else {
                        rejected++;
                    }
                }
            }
        }

        double unallocated = Math.max(0.0, requiredPowerKw - allocatedTotal);
        if (unallocated > 0.0 && !reversingIds.isEmpty() && committedPower.isEmpty()) {
            mode = BalancingMode.WAITING_FOR_REVERSAL_IDLE;
        }

        return new BalancingResult(
                zoneId,
                mode,
                preBatteryBalance,
                snapshot.netPowerBalance(),
                allocatedTotal,
                chargingMode ? unallocated : 0.0,
                chargingMode ? 0.0 : unallocated,
                allocations,
                rejected,
                now);
    }

    private double computeCommittedPower(
            BatteryMetrics battery,
            ActiveCommandSnapshot activeCmd,
            CommandType targetCommand,
            BatteryState targetState) {
        if (activeCmd != null && activeCmd.commandType() == targetCommand && activeCmd.targetPower() != null) {
            return Math.max(0.0, activeCmd.targetPower().doubleValue());
        }
        if (battery.currentState() == targetState) {
            return targetState == BatteryState.CHARGING
                    ? Math.max(0.0, battery.currentChargingPowerKw())
                    : Math.max(0.0, battery.currentDischargingPowerKw());
        }
        return 0.0;
    }

    private boolean isEligibleForAllocation(
            BatteryMetrics battery,
            BatteryState targetState,
            boolean chargingMode,
            Instant now,
            long controlIntervalMs) {
        if (!battery.online() || !battery.enabled() || !battery.healthy()
                || battery.currentState() == BatteryState.FAULT
                || !battery.hasValidCapacity()
                || !battery.isTelemetryFresh(now, properties.getTelemetryMaxAgeMs())) {
            return false;
        }
        if (battery.currentState() != BatteryState.IDLE && battery.currentState() != targetState) {
            return false;
        }
        if (chargingMode) {
            return !battery.isAboveOrAtMaxThreshold() && battery.availableChargingPowerKw(controlIntervalMs) > 0.0;
        }
        return !battery.isBelowOrAtMinThreshold() && battery.availableDischargingPowerKw(controlIntervalMs) > 0.0;
    }

    private boolean isPeakLoadRuleTriggered(ZoneSnapshot snapshot) {
        double ratedCapacity = properties.getRatedGridCapacityKw();
        if (ratedCapacity <= 0.0) {
            return false;
        }
        double loadPct = (snapshot.totalPowerConsumption() / ratedCapacity) * 100.0;
        return loadPct > properties.getPeakLoadThresholdPct() && snapshot.preBatteryPowerBalance() < 0.0;
    }
}
