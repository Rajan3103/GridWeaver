package com.gridweaver.backend.statemachine.action;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Service.ControlCommandPersistenceService;
import com.gridweaver.backend.Service.DeviceCommandService;
import com.gridweaver.backend.Service.GridZoneAggregationService;
import com.gridweaver.backend.model.BatteryTransitionContext;

@Component
public class FaultAction implements BatteryTransitionAction {

    private static final Logger log = LoggerFactory.getLogger(FaultAction.class);

    private final DeviceCommandService deviceCommandService;
    private final ControlCommandPersistenceService persistenceService;
    private final GridZoneAggregationService aggregationService;

    public FaultAction(
            DeviceCommandService deviceCommandService,
            ControlCommandPersistenceService persistenceService,
            GridZoneAggregationService aggregationService) {
        this.deviceCommandService = deviceCommandService;
        this.persistenceService = persistenceService;
        this.aggregationService = aggregationService;
    }

    @Override
    public ActionResult execute(BatteryTransitionContext context) {
        UUID deviceId = context.deviceId();
        String faultReason = (context.reason() == null || context.reason().isBlank())
                ? "Battery fault detected"
                : context.reason();

        aggregationService.markBatteryFaultedAndDirty(deviceId, faultReason);
        deviceCommandService.cancelActiveCommand(deviceId, "Cancelled due to fault: " + faultReason);

        UUID stopCommandId = null;
        if (deviceCommandService.isDeviceConnected(deviceId)
                && context.metrics() != null
                && context.metrics().enabled()) {
            try {
                ControlCommandResponse response = deviceCommandService
                        .sendBatteryCommandAllowingFaultStop(deviceId, "Emergency stop: " + faultReason);
                stopCommandId = response.getCommandId();
            } catch (RuntimeException ex) {
                log.warn("Failed to dispatch emergency STOP to faulted battery {}: {}", deviceId, ex.getMessage());
                persistenceService.updateBatteryDesiredState(deviceId, BatteryState.IDLE);
            }
        } else {
            persistenceService.updateBatteryDesiredState(deviceId, BatteryState.IDLE);
        }

        if (context.metrics() != null && context.metrics().zoneId() != null) {
            aggregationService.markZoneDirty(context.metrics().zoneId());
        }

        return ActionResult.ok(stopCommandId, "Battery moved to FAULT and excluded from allocation: " + faultReason);
    }
}
