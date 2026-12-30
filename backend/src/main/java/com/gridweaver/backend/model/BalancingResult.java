package com.gridweaver.backend.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BalancingResult(
        UUID zoneId,
        BalancingMode mode,
        double preBatteryBalanceKw,
        double netPowerBalanceKw,
        double allocatedPowerKw,
        double remainingSurplusKw,
        double remainingDeficitKw,
        List<BatteryPowerAllocation> allocations,
        int rejectedCount,
        Instant evaluatedAt) {

    public enum BalancingMode {
        SURPLUS_CHARGING,
        DEFICIT_DISCHARGING,
        BALANCED_STOP,
        DEADBAND_HOLD,
        WAITING_FOR_REVERSAL_IDLE
    }
}
