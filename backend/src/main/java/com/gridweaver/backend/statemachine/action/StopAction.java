package com.gridweaver.backend.statemachine.action;

import org.springframework.stereotype.Component;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Service.ControlCommandPersistenceService;
import com.gridweaver.backend.Service.DeviceCommandService;
import com.gridweaver.backend.Service.GridZoneAggregationService;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.model.BatteryTransitionContext;

@Component
public class StopAction implements BatteryTransitionAction {

    private final DeviceCommandService deviceCommandService;
    private final ControlCommandPersistenceService persistenceService;
    private final GridZoneAggregationService aggregationService;

    public StopAction(
            DeviceCommandService deviceCommandService,
            ControlCommandPersistenceService persistenceService,
            GridZoneAggregationService aggregationService) {
        this.deviceCommandService = deviceCommandService;
        this.persistenceService = persistenceService;
        this.aggregationService = aggregationService;
    }

    @Override
    public ActionResult execute(BatteryTransitionContext context) {
        deviceCommandService.cancelActiveCommand(
                context.deviceId(),
                "Superseded by " + context.event().name());

        if (context.event() == BatteryEvent.FAULT_CLEARED) {
            persistenceService.updateBatteryDesiredState(context.deviceId(), BatteryState.IDLE);
            aggregationService.markBatteryDesiredState(context.deviceId(), BatteryState.IDLE);
            if (context.metrics() != null && context.metrics().zoneId() != null) {
                aggregationService.markZoneDirty(context.metrics().zoneId());
            }
            return ActionResult.ok(null, "Fault cleared; battery returned to IDLE");
        }

        if (!deviceCommandService.isDeviceConnected(context.deviceId())) {
            persistenceService.updateBatteryDesiredState(context.deviceId(), BatteryState.IDLE);
            aggregationService.markBatteryDesiredState(context.deviceId(), BatteryState.IDLE);
            return ActionResult.ok(null, "Battery offline; desiredState set to IDLE");
        }

        try {
            ControlCommandResponse response = deviceCommandService.sendStopCommand(
                    context.deviceId(),
                    context.reason());
            aggregationService.markBatteryDesiredState(context.deviceId(), BatteryState.IDLE);
            return ActionResult.ok(response.getCommandId(), "STOP command dispatched");
        } catch (RuntimeException ex) {
            return ActionResult.fail(ex.getMessage());
        }
    }
}
