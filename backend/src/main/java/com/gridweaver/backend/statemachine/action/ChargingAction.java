package com.gridweaver.backend.statemachine.action;

import org.springframework.stereotype.Component;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Service.DeviceCommandService;
import com.gridweaver.backend.Service.GridZoneAggregationService;
import com.gridweaver.backend.model.BatteryTransitionContext;

@Component
public class ChargingAction implements BatteryTransitionAction {

    private final DeviceCommandService deviceCommandService;
    private final GridZoneAggregationService aggregationService;

    public ChargingAction(
            DeviceCommandService deviceCommandService,
            GridZoneAggregationService aggregationService) {
        this.deviceCommandService = deviceCommandService;
        this.aggregationService = aggregationService;
    }

    @Override
    public ActionResult execute(BatteryTransitionContext context) {
        try {
            ControlCommandResponse response = deviceCommandService.sendChargeCommand(
                    context.deviceId(),
                    context.requestedPowerKw(),
                    context.reason());
            aggregationService.markBatteryDesiredState(context.deviceId(), BatteryState.CHARGING);
            return ActionResult.ok(response.getCommandId(), "CHARGE command dispatched");
        } catch (RuntimeException ex) {
            return ActionResult.fail(ex.getMessage());
        }
    }
}
