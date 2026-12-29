package com.gridweaver.backend.statemachine.action;

import org.springframework.stereotype.Component;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Service.DeviceCommandService;
import com.gridweaver.backend.Service.GridZoneAggregationService;
import com.gridweaver.backend.model.BatteryTransitionContext;

@Component
public class DischargingAction implements BatteryTransitionAction {

    private final DeviceCommandService deviceCommandService;
    private final GridZoneAggregationService aggregationService;

    public DischargingAction(
            DeviceCommandService deviceCommandService,
            GridZoneAggregationService aggregationService) {
        this.deviceCommandService = deviceCommandService;
        this.aggregationService = aggregationService;
    }

    @Override
    public ActionResult execute(BatteryTransitionContext context) {
        try {
            ControlCommandResponse response = deviceCommandService.sendDischargeCommand(
                    context.deviceId(),
                    context.requestedPowerKw(),
                    context.reason());
            aggregationService.markBatteryDesiredState(context.deviceId(), BatteryState.DISCHARGING);
            return ActionResult.ok(response.getCommandId(), "DISCHARGE command dispatched");
        } catch (RuntimeException ex) {
            return ActionResult.fail(ex.getMessage());
        }
    }
}
