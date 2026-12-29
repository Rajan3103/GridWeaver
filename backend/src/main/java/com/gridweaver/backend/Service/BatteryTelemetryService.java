package com.gridweaver.backend.Service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.DeviceHandling.DTO.BatteryTelemetry;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.model.BatteryMetrics;

@Service
public class BatteryTelemetryService {

    private final BatteryNodeRepository batteryNodeRepository;
    private final GridZoneAggregationService aggregationService;
    private final NodeCommandDispatcher commandDispatcher;
    private final BatteryStateMachineService stateMachineService;
    private final GridBalancingProperties properties;

    public BatteryTelemetryService(
            BatteryNodeRepository batteryNodeRepository,
            GridZoneAggregationService aggregationService,
            NodeCommandDispatcher commandDispatcher,
            BatteryStateMachineService stateMachineService,
            GridBalancingProperties properties) {
        this.batteryNodeRepository = batteryNodeRepository;
        this.aggregationService = aggregationService;
        this.commandDispatcher = commandDispatcher;
        this.stateMachineService = stateMachineService;
        this.properties = properties;
    }

    public BatteryNode processTelemetry(UUID deviceId, BatteryTelemetry telemetry, UUID sessionId) {
        Instant receivedAt = Instant.now();
        Instant telemetryTs = telemetry.getDeviceTimestamp() != null ? telemetry.getDeviceTimestamp() : receivedAt;
        PersistedBatteryUpdate update = persistBatteryTelemetry(deviceId, telemetry, receivedAt);
        BatteryNode saved = update.batteryNode();

        String faultReason = detectFaultReason(saved, telemetry);
        boolean healthy = faultReason == null;
        BatteryEvent triggerEvent = determineTriggerEvent(update.previousState(), saved.getCurrentState(), !healthy);

        commandDispatcher.reconcileBatteryTelemetry(saved, update.previousState(), triggerEvent);

        BatteryMetrics metrics = BatteryMetrics.fromEntity(
                saved, update.zoneId(), true, healthy, faultReason, telemetryTs, properties);
        if (update.zoneId() != null) {
            UUID effectiveSession = telemetry.getSessionId() != null ? telemetry.getSessionId() : sessionId;
            aggregationService.recordBatteryReading(
                    update.zoneId(),
                    metrics,
                    telemetry.getSequenceNumber(),
                    effectiveSession,
                    telemetry.getDeviceTimestamp());
        }

        BatteryState reportedState = saved.getCurrentState() != null ? saved.getCurrentState() : BatteryState.IDLE;
        BatteryState logicalBefore = stateMachineService.getLogicalState(deviceId);
        if (healthy && logicalBefore != BatteryState.FAULT) {
            stateMachineService.syncConfirmedState(deviceId, reportedState, saved.getDesiredState());
        }

        // Critical faults and SOC limit events bypass periodic scheduling.
        if (!healthy && logicalBefore != BatteryState.FAULT) {
            stateMachineService.sendEvent(deviceId, BatteryEvent.FAULT_DETECTED, 0.0, faultReason);
        } else if (healthy && Boolean.FALSE.equals(telemetry.getFault()) && logicalBefore == BatteryState.FAULT) {
            stateMachineService.sendEvent(deviceId, BatteryEvent.FAULT_CLEARED, 0.0, "Fault cleared by healthy telemetry");
        } else if (healthy && logicalBefore != BatteryState.FAULT
                && reportedState == BatteryState.CHARGING && metrics.isAboveOrAtMaxThreshold()) {
            stateMachineService.sendEvent(deviceId, BatteryEvent.BATTERY_FULL, 0.0, "Battery reached maxChargeThreshold");
        } else if (healthy && logicalBefore != BatteryState.FAULT
                && reportedState == BatteryState.DISCHARGING && metrics.isBelowOrAtMinThreshold()) {
            stateMachineService.sendEvent(deviceId, BatteryEvent.BATTERY_LOW, 0.0, "Battery reached minChargeThreshold");
        }

        return saved;
    }

    @Transactional
    protected PersistedBatteryUpdate persistBatteryTelemetry(
            UUID deviceId,
            BatteryTelemetry telemetry,
            Instant receivedAt) {
        BatteryNode batteryNode = batteryNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Device not found: " + deviceId));

        BatteryState previousState = batteryNode.getCurrentState();
        batteryNode.setStoredEnergy(telemetry.getStoredEnergyKw());
        batteryNode.setCurrentChargingPower(telemetry.getCurrentChargingPower());
        batteryNode.setCurrentDischargingPower(telemetry.getCurrentDischargingPower());
        batteryNode.setTotalEnergyCharged(telemetry.getTotalEnergyCharged());
        batteryNode.setTotalEnergyDischarged(telemetry.getTotalEnergyDischarged());
        batteryNode.setCurrentState(telemetry.getCurrentState());
        batteryNode.setTemperature(telemetry.getTemperature());
        batteryNode.setLastSeenAt(receivedAt);

        BatteryNode saved = batteryNodeRepository.save(batteryNode);
        UUID zoneId = saved.getGridZone() != null ? saved.getGridZone().getId() : null;
        return new PersistedBatteryUpdate(saved, previousState, zoneId);
    }

    private String detectFaultReason(BatteryNode node, BatteryTelemetry telemetry) {
        if (Boolean.TRUE.equals(telemetry.getFault()) || node.getCurrentState() == BatteryState.FAULT) {
            return (telemetry.getFaultReason() != null && !telemetry.getFaultReason().isBlank())
                    ? telemetry.getFaultReason()
                    : "Device reported FAULT condition";
        }
        if (telemetry.getTemperature() != null
                && telemetry.getTemperature() > properties.getMaxBatteryTemperatureC()) {
            return "Battery over-temperature: " + telemetry.getTemperature() + " C";
        }
        if (node.getEnergyCapacity() == null || node.getEnergyCapacity() <= 0.0) {
            return "Invalid battery energyCapacity";
        }
        if (node.getStoredEnergy() != null && node.getStoredEnergy() < 0.0) {
            return "Invalid negative storedEnergy reading";
        }
        return null;
    }

    private static BatteryEvent determineTriggerEvent(
            BatteryState previousState,
            BatteryState currentState,
            boolean faulted) {
        if (faulted && previousState != BatteryState.FAULT) {
            return BatteryEvent.FAULT_DETECTED;
        }
        if (previousState == BatteryState.FAULT && currentState == BatteryState.IDLE) {
            return BatteryEvent.FAULT_CLEARED;
        }
        return null;
    }

    private record PersistedBatteryUpdate(BatteryNode batteryNode, BatteryState previousState, UUID zoneId) {
    }
}
