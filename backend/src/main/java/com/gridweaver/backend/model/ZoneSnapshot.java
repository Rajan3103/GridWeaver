package com.gridweaver.backend.model;

import java.time.Instant;
import java.util.UUID;

public record ZoneSnapshot(
        UUID zoneId,
        double totalPowerGeneration,
        double totalPowerConsumption,
        double totalChargingPower,
        double totalDischargingPower,
        double totalStoredEnergy,
        double totalStorageCapacity,
        double availableChargingPower,
        double availableDischargingPower,
        double netPowerBalance,
        int onlineNodeCount,
        Instant lastUpdatedAt) {

    public double preBatteryPowerBalance() {
        return totalPowerGeneration - totalPowerConsumption;
    }
}
