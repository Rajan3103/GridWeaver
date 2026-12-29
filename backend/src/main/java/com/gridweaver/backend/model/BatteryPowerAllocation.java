package com.gridweaver.backend.model;

import java.util.UUID;

import com.gridweaver.backend.Entity.ControlCommand.CommandType;

public record BatteryPowerAllocation(
        UUID deviceId,
        CommandType commandType,
        double targetPowerKw,
        double socPct,
        String reason) {
}
