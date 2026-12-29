package com.gridweaver.backend.model;

import java.time.Instant;
import java.util.UUID;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;

public record BatteryMetrics(
        UUID deviceId,
        UUID zoneId,
        boolean enabled,
        boolean online,
        boolean healthy,
        double energyCapacityKwh,
        double storedEnergyKwh,
        double maxChargingPowerKw,
        double maxDischargingPowerKw,
        double minChargeThresholdKwh,
        double maxChargeThresholdKwh,
        double chargingEfficiency,
        double currentChargingPowerKw,
        double currentDischargingPowerKw,
        Double temperatureC,
        BatteryState currentState,
        BatteryState desiredState,
        Instant lastTelemetryAt,
        String faultReason) {

    public boolean hasValidCapacity() {
        return energyCapacityKwh > 0.0;
    }

    public double socPct() {
        if (!hasValidCapacity()) {
            return 0.0;
        }
        return (storedEnergyKwh / energyCapacityKwh) * 100.0;
    }

    public boolean isTelemetryFresh(Instant now, long maxAgeMs) {
        if (lastTelemetryAt == null) {
            return false;
        }
        return !now.isAfter(lastTelemetryAt.plusMillis(Math.max(0L, maxAgeMs)));
    }

    public double availableChargingPowerKw(long controlIntervalMs) {
        if (!enabled || !online || !healthy || currentState == BatteryState.FAULT || !hasValidCapacity()) {
            return 0.0;
        }
        double headroomKwh = Math.max(0.0, maxChargeThresholdKwh - storedEnergyKwh);
        if (headroomKwh <= 0.0 || maxChargingPowerKw <= 0.0) {
            return 0.0;
        }
        double intervalHours = Math.max(1L, controlIntervalMs) / 3_600_000.0;
        double efficiency = normalizeEfficiency(chargingEfficiency);
        double energyLimitedKw = headroomKwh / (efficiency * intervalHours);
        return Math.min(maxChargingPowerKw, energyLimitedKw);
    }

    public double availableDischargingPowerKw(long controlIntervalMs) {
        if (!enabled || !online || !healthy || currentState == BatteryState.FAULT || !hasValidCapacity()) {
            return 0.0;
        }
        double usableEnergyKwh = Math.max(0.0, storedEnergyKwh - minChargeThresholdKwh);
        if (usableEnergyKwh <= 0.0 || maxDischargingPowerKw <= 0.0) {
            return 0.0;
        }
        double intervalHours = Math.max(1L, controlIntervalMs) / 3_600_000.0;
        double energyLimitedKw = usableEnergyKwh / intervalHours;
        return Math.min(maxDischargingPowerKw, energyLimitedKw);
    }

    public boolean isBelowOrAtMinThreshold() {
        return hasValidCapacity() && storedEnergyKwh <= minChargeThresholdKwh;
    }

    public boolean isAboveOrAtMaxThreshold() {
        return hasValidCapacity() && storedEnergyKwh >= maxChargeThresholdKwh;
    }

    public static double normalizeEfficiency(Double raw) {
        if (raw == null || raw <= 0.0) {
            return 1.0;
        }
        return raw > 1.0 ? raw / 100.0 : raw;
    }

    public static BatteryMetrics fromEntity(
            BatteryNode node,
            boolean online,
            boolean healthy,
            String faultReason,
            Instant lastTelemetryAt,
            GridBalancingProperties props) {
        UUID zoneId = node.getGridZone() != null ? node.getGridZone().getId() : null;
        return fromEntity(node, zoneId, online, healthy, faultReason, lastTelemetryAt, props);
    }

    public static BatteryMetrics fromEntity(
            BatteryNode node,
            UUID zoneId,
            boolean online,
            boolean healthy,
            String faultReason,
            Instant lastTelemetryAt,
            GridBalancingProperties props) {
        double capacity = valueOrZero(node.getEnergyCapacity());
        double minThreshold = node.getMinChargeThreshold() != null
                ? node.getMinChargeThreshold()
                : (props.getMinBatterySocPct() / 100.0) * capacity;
        double maxThreshold = node.getMaxChargeThreshold() != null
                ? node.getMaxChargeThreshold()
                : (props.getMaxBatterySocPct() / 100.0) * capacity;
        BatteryState current = node.getCurrentState() != null ? node.getCurrentState() : BatteryState.IDLE;
        BatteryState desired = node.getDesiredState() != null ? node.getDesiredState() : current;

        return new BatteryMetrics(
                node.getId(),
                zoneId,
                node.isEnabled(),
                online,
                healthy,
                capacity,
                valueOrZero(node.getStoredEnergy()),
                valueOrZero(node.getMaxChargingPower()),
                valueOrZero(node.getMaxDischargingPower()),
                minThreshold,
                maxThreshold,
                normalizeEfficiency(node.getChargingEfficiency()),
                valueOrZero(node.getCurrentChargingPower()),
                valueOrZero(node.getCurrentDischargingPower()),
                node.getTemperature(),
                current,
                desired,
                lastTelemetryAt != null ? lastTelemetryAt : node.getLastSeenAt(),
                faultReason);
    }

    private static double valueOrZero(Double value) {
        return value != null ? value : 0.0;
    }
}
