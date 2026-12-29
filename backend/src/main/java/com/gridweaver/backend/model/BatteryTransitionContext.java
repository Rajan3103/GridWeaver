package com.gridweaver.backend.model;

import java.time.Instant;
import java.util.UUID;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.enums.BatteryEvent;

public record BatteryTransitionContext(
        UUID deviceId,
        BatteryState currentState,
        BatteryEvent event,
        BatteryMetrics metrics,
        double requestedPowerKw,
        String reason,
        boolean hasConflictingPendingCommand,
        boolean deviceAuthenticated,
        Instant evaluatedAt) {
}
