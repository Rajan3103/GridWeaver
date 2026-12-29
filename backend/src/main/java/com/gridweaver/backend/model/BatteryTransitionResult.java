package com.gridweaver.backend.model;

import java.util.UUID;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.enums.BatteryEvent;

public record BatteryTransitionResult(
        UUID deviceId,
        BatteryState fromState,
        BatteryState targetState,
        BatteryEvent event,
        boolean accepted,
        UUID commandId,
        String message) {

    public static BatteryTransitionResult rejected(
            UUID deviceId,
            BatteryState fromState,
            BatteryEvent event,
            String message) {
        return new BatteryTransitionResult(deviceId, fromState, fromState, event, false, null, message);
    }
}
