package com.gridweaver.backend.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.model.BatteryMetrics;
import com.gridweaver.backend.model.ZoneSnapshot;

@Service
public class GridZoneAggregationService {

    private final GridBalancingProperties properties;
    private final ConcurrentHashMap<UUID, ZoneAccumulator> zones = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> deviceZoneIndex = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, BatteryMetrics> batteryMetricsByDeviceId = new ConcurrentHashMap<>();
    private final Set<UUID> dirtyZones = ConcurrentHashMap.newKeySet();

    public GridZoneAggregationService(GridBalancingProperties properties) {
        this.properties = properties;
    }

    public boolean recordSolarReading(
            UUID zoneId,
            UUID deviceId,
            double powerKw,
            boolean online,
            Long sequenceNumber,
            UUID sessionId,
            Instant timestamp) {
        if (zoneId == null || deviceId == null) {
            return false;
        }
        ZoneAccumulator acc = zones.computeIfAbsent(zoneId, ZoneAccumulator::new);
        Instant effectiveTs = timestamp != null ? timestamp : Instant.now();
        double clampedPower = Math.max(0.0, powerKw);
        double effectivePower = online ? clampedPower : 0.0;

        acc.lock.lock();
        try {
            SolarEntry prev = acc.solars.get(deviceId);
            if (prev != null && isDuplicateOrOutOfOrder(
                    prev.sequenceNumber, prev.sessionId, prev.timestamp,
                    sequenceNumber, sessionId, timestamp,
                    Double.compare(prev.rawPowerKw, clampedPower) == 0 && prev.online == online)) {
                return false;
            }

            double prevEffective = prev != null ? prev.effectivePowerKw : 0.0;
            boolean wasOnline = prev != null && prev.online;

            acc.totalPowerGeneration = clampNonNegative(acc.totalPowerGeneration - prevEffective + effectivePower);
            updateOnlineCount(acc, wasOnline, online);
            acc.solars.put(deviceId, new SolarEntry(clampedPower, effectivePower, online, sequenceNumber, sessionId, effectiveTs));
            acc.lastUpdatedAt = effectiveTs;
            deviceZoneIndex.put(deviceId, zoneId);

            if (prev == null || wasOnline != online
                    || Math.abs(effectivePower - prevEffective) >= properties.getSignificantDeltaKw()) {
                dirtyZones.add(zoneId);
            }
            return true;
        } finally {
            acc.lock.unlock();
        }
    }

    public boolean recordSmartMeterReading(
            UUID zoneId,
            UUID deviceId,
            double consumptionKw,
            boolean online,
            Long sequenceNumber,
            UUID sessionId,
            Instant timestamp) {
        if (zoneId == null || deviceId == null) {
            return false;
        }
        ZoneAccumulator acc = zones.computeIfAbsent(zoneId, ZoneAccumulator::new);
        Instant effectiveTs = timestamp != null ? timestamp : Instant.now();
        double clampedDemand = Math.max(0.0, consumptionKw);

        acc.lock.lock();
        try {
            MeterEntry prev = acc.meters.get(deviceId);
            if (prev != null && isDuplicateOrOutOfOrder(
                    prev.sequenceNumber, prev.sessionId, prev.timestamp,
                    sequenceNumber, sessionId, timestamp,
                    Double.compare(prev.consumptionKw, clampedDemand) == 0 && prev.online == online)) {
                return false;
            }

            double prevDemand = prev != null ? prev.consumptionKw : 0.0;
            boolean wasOnline = prev != null && prev.online;

            acc.totalPowerConsumption = clampNonNegative(acc.totalPowerConsumption - prevDemand + clampedDemand);
            updateOnlineCount(acc, wasOnline, online);
            acc.meters.put(deviceId, new MeterEntry(clampedDemand, online, sequenceNumber, sessionId, effectiveTs));
            acc.lastUpdatedAt = effectiveTs;
            deviceZoneIndex.put(deviceId, zoneId);

            if (prev == null || wasOnline != online
                    || Math.abs(clampedDemand - prevDemand) >= properties.getSignificantDeltaKw()) {
                dirtyZones.add(zoneId);
            }
            return true;
        } finally {
            acc.lock.unlock();
        }
    }

    public boolean recordBatteryReading(
            UUID zoneId,
            BatteryMetrics metrics,
            Long sequenceNumber,
            UUID sessionId,
            Instant timestamp) {
        if (zoneId == null || metrics == null || metrics.deviceId() == null) {
            return false;
        }
        UUID deviceId = metrics.deviceId();
        ZoneAccumulator acc = zones.computeIfAbsent(zoneId, ZoneAccumulator::new);
        Instant effectiveTs = timestamp != null ? timestamp : (metrics.lastTelemetryAt() != null ? metrics.lastTelemetryAt() : Instant.now());
        long controlIntervalMs = properties.getControlIntervalMs();

        double nextCharging = metrics.online() ? Math.max(0.0, metrics.currentChargingPowerKw()) : 0.0;
        double nextDischarging = metrics.online() ? Math.max(0.0, metrics.currentDischargingPowerKw()) : 0.0;
        double nextStored = Math.max(0.0, metrics.storedEnergyKwh());
        double nextCapacity = Math.max(0.0, metrics.energyCapacityKwh());
        double nextAvailCharge = metrics.availableChargingPowerKw(controlIntervalMs);
        double nextAvailDischarge = metrics.availableDischargingPowerKw(controlIntervalMs);

        acc.lock.lock();
        try {
            BatteryEntry prev = acc.batteries.get(deviceId);
            boolean unchanged = prev != null
                    && prev.metrics.online() == metrics.online()
                    && prev.metrics.healthy() == metrics.healthy()
                    && prev.metrics.currentState() == metrics.currentState()
                    && Double.compare(prev.chargingKw, nextCharging) == 0
                    && Double.compare(prev.dischargingKw, nextDischarging) == 0
                    && Double.compare(prev.storedKwh, nextStored) == 0;

            if (prev != null && isDuplicateOrOutOfOrder(
                    prev.sequenceNumber, prev.sessionId, prev.timestamp,
                    sequenceNumber, sessionId, timestamp,
                    unchanged)) {
                return false;
            }

            double prevCharging = prev != null ? prev.chargingKw : 0.0;
            double prevDischarging = prev != null ? prev.dischargingKw : 0.0;
            double prevStored = prev != null ? prev.storedKwh : 0.0;
            double prevCapacity = prev != null ? prev.capacityKwh : 0.0;
            double prevAvailCharge = prev != null ? prev.availChargeKw : 0.0;
            double prevAvailDischarge = prev != null ? prev.availDischargeKw : 0.0;
            boolean wasOnline = prev != null && prev.metrics.online();

            acc.totalChargingPower = clampNonNegative(acc.totalChargingPower - prevCharging + nextCharging);
            acc.totalDischargingPower = clampNonNegative(acc.totalDischargingPower - prevDischarging + nextDischarging);
            acc.totalStoredEnergy = clampNonNegative(acc.totalStoredEnergy - prevStored + nextStored);
            acc.totalStorageCapacity = clampNonNegative(acc.totalStorageCapacity - prevCapacity + nextCapacity);
            acc.availableChargingPower = clampNonNegative(acc.availableChargingPower - prevAvailCharge + nextAvailCharge);
            acc.availableDischargingPower = clampNonNegative(acc.availableDischargingPower - prevAvailDischarge + nextAvailDischarge);
            updateOnlineCount(acc, wasOnline, metrics.online());

            acc.batteries.put(deviceId, new BatteryEntry(
                    metrics, nextCharging, nextDischarging, nextStored, nextCapacity,
                    nextAvailCharge, nextAvailDischarge, sequenceNumber, sessionId, effectiveTs));
            acc.lastUpdatedAt = effectiveTs;
            deviceZoneIndex.put(deviceId, zoneId);
            batteryMetricsByDeviceId.put(deviceId, metrics);

            boolean stateChanged = prev == null
                    || wasOnline != metrics.online()
                    || prev.metrics.healthy() != metrics.healthy()
                    || prev.metrics.currentState() != metrics.currentState()
                    || Math.abs(nextCharging - prevCharging) >= properties.getSignificantDeltaKw()
                    || Math.abs(nextDischarging - prevDischarging) >= properties.getSignificantDeltaKw();
            if (stateChanged) {
                dirtyZones.add(zoneId);
            }
            return true;
        } finally {
            acc.lock.unlock();
        }
    }

    public void markDeviceDisconnected(UUID deviceId) {
        UUID zoneId = deviceZoneIndex.get(deviceId);
        if (zoneId == null) {
            return;
        }
        ZoneAccumulator acc = zones.get(zoneId);
        if (acc == null) {
            return;
        }

        acc.lock.lock();
        try {
            Instant now = Instant.now();

            SolarEntry solar = acc.solars.get(deviceId);
            if (solar != null && solar.online) {
                acc.totalPowerGeneration = clampNonNegative(acc.totalPowerGeneration - solar.effectivePowerKw);
                updateOnlineCount(acc, true, false);
                acc.solars.put(deviceId, new SolarEntry(
                        solar.rawPowerKw, 0.0, false, solar.sequenceNumber, solar.sessionId, now));
                acc.lastUpdatedAt = now;
                dirtyZones.add(zoneId);
                return;
            }

            MeterEntry meter = acc.meters.get(deviceId);
            if (meter != null && meter.online) {
                // Disconnected smart meter must NOT be interpreted as zero consumer demand.
                updateOnlineCount(acc, true, false);
                acc.meters.put(deviceId, new MeterEntry(
                        meter.consumptionKw, false, meter.sequenceNumber, meter.sessionId, now));
                acc.lastUpdatedAt = now;
                return;
            }

            BatteryEntry battery = acc.batteries.get(deviceId);
            if (battery != null && battery.metrics.online()) {
                BatteryMetrics offline = copyBatteryOnlineAndState(battery.metrics, false, battery.metrics.healthy(), battery.metrics.currentState(), battery.metrics.desiredState(), battery.metrics.faultReason());
                applyBatteryDeltaLocked(acc, battery, offline, now);
                dirtyZones.add(zoneId);
            }
        } finally {
            acc.lock.unlock();
        }
    }

    public void markBatteryFaultedAndDirty(UUID deviceId, String faultReason) {
        UUID zoneId = deviceZoneIndex.get(deviceId);
        if (zoneId == null) {
            BatteryMetrics existing = batteryMetricsByDeviceId.get(deviceId);
            if (existing != null) {
                batteryMetricsByDeviceId.put(deviceId, copyBatteryOnlineAndState(
                        existing, existing.online(), false, BatteryState.FAULT, BatteryState.IDLE, faultReason));
            }
            return;
        }
        ZoneAccumulator acc = zones.get(zoneId);
        if (acc == null) {
            return;
        }

        acc.lock.lock();
        try {
            BatteryEntry prev = acc.batteries.get(deviceId);
            if (prev == null) {
                return;
            }
            BatteryMetrics faulted = copyBatteryOnlineAndState(
                    prev.metrics, prev.metrics.online(), false, BatteryState.FAULT, BatteryState.IDLE, faultReason);
            applyBatteryDeltaLocked(acc, prev, faulted, Instant.now());
            dirtyZones.add(zoneId);
        } finally {
            acc.lock.unlock();
        }
    }

    public void markBatteryDesiredState(UUID deviceId, BatteryState desiredState) {
        UUID zoneId = deviceZoneIndex.get(deviceId);
        if (zoneId == null) {
            BatteryMetrics existing = batteryMetricsByDeviceId.get(deviceId);
            if (existing != null) {
                batteryMetricsByDeviceId.put(deviceId, copyBatteryOnlineAndState(
                        existing, existing.online(), existing.healthy(), existing.currentState(), desiredState, existing.faultReason()));
            }
            return;
        }
        ZoneAccumulator acc = zones.get(zoneId);
        if (acc == null) {
            return;
        }

        acc.lock.lock();
        try {
            BatteryEntry prev = acc.batteries.get(deviceId);
            if (prev == null) {
                return;
            }
            BatteryMetrics updated = copyBatteryOnlineAndState(
                    prev.metrics, prev.metrics.online(), prev.metrics.healthy(), prev.metrics.currentState(), desiredState, prev.metrics.faultReason());
            acc.batteries.put(deviceId, new BatteryEntry(
                    updated, prev.chargingKw, prev.dischargingKw, prev.storedKwh, prev.capacityKwh,
                    prev.availChargeKw, prev.availDischargeKw, prev.sequenceNumber, prev.sessionId, prev.timestamp));
            batteryMetricsByDeviceId.put(deviceId, updated);
        } finally {
            acc.lock.unlock();
        }
    }

    public void markZoneDirty(UUID zoneId) {
        if (zoneId != null) {
            dirtyZones.add(zoneId);
        }
    }

    public Set<UUID> drainDirtyZones() {
        Set<UUID> drained = new HashSet<>();
        dirtyZones.removeIf(zoneId -> {
            drained.add(zoneId);
            return true;
        });
        return drained;
    }

    public Optional<ZoneSnapshot> getZoneSnapshot(UUID zoneId) {
        ZoneAccumulator acc = zones.get(zoneId);
        if (acc == null) {
            return Optional.empty();
        }
        acc.lock.lock();
        try {
            double netBalance = acc.totalPowerGeneration
                    + acc.totalDischargingPower
                    - acc.totalPowerConsumption
                    - acc.totalChargingPower;
            return Optional.of(new ZoneSnapshot(
                    acc.zoneId,
                    acc.totalPowerGeneration,
                    acc.totalPowerConsumption,
                    acc.totalChargingPower,
                    acc.totalDischargingPower,
                    acc.totalStoredEnergy,
                    acc.totalStorageCapacity,
                    acc.availableChargingPower,
                    acc.availableDischargingPower,
                    netBalance,
                    acc.onlineNodeCount,
                    acc.lastUpdatedAt));
        } finally {
            acc.lock.unlock();
        }
    }

    public List<BatteryMetrics> getZoneBatteries(UUID zoneId) {
        ZoneAccumulator acc = zones.get(zoneId);
        if (acc == null) {
            return List.of();
        }
        acc.lock.lock();
        try {
            List<BatteryMetrics> result = new ArrayList<>(acc.batteries.size());
            for (BatteryEntry entry : acc.batteries.values()) {
                result.add(entry.metrics);
            }
            return result;
        } finally {
            acc.lock.unlock();
        }
    }

    public Optional<BatteryMetrics> getBatteryMetrics(UUID deviceId) {
        return Optional.ofNullable(batteryMetricsByDeviceId.get(deviceId));
    }

    public Collection<BatteryMetrics> getAllBatteryMetrics() {
        return List.copyOf(batteryMetricsByDeviceId.values());
    }

    public void clear() {
        zones.clear();
        deviceZoneIndex.clear();
        batteryMetricsByDeviceId.clear();
        dirtyZones.clear();
    }

    private void applyBatteryDeltaLocked(
            ZoneAccumulator acc,
            BatteryEntry prev,
            BatteryMetrics next,
            Instant now) {
        double nextCharging = next.online() ? Math.max(0.0, next.currentChargingPowerKw()) : 0.0;
        double nextDischarging = next.online() ? Math.max(0.0, next.currentDischargingPowerKw()) : 0.0;
        double nextAvailCharge = next.availableChargingPowerKw(properties.getControlIntervalMs());
        double nextAvailDischarge = next.availableDischargingPowerKw(properties.getControlIntervalMs());

        acc.totalChargingPower = clampNonNegative(acc.totalChargingPower - prev.chargingKw + nextCharging);
        acc.totalDischargingPower = clampNonNegative(acc.totalDischargingPower - prev.dischargingKw + nextDischarging);
        acc.availableChargingPower = clampNonNegative(acc.availableChargingPower - prev.availChargeKw + nextAvailCharge);
        acc.availableDischargingPower = clampNonNegative(acc.availableDischargingPower - prev.availDischargeKw + nextAvailDischarge);
        updateOnlineCount(acc, prev.metrics.online(), next.online());

        acc.batteries.put(next.deviceId(), new BatteryEntry(
                next, nextCharging, nextDischarging, prev.storedKwh, prev.capacityKwh,
                nextAvailCharge, nextAvailDischarge, prev.sequenceNumber, prev.sessionId, prev.timestamp));
        acc.lastUpdatedAt = now;
        batteryMetricsByDeviceId.put(next.deviceId(), next);
    }

    private static boolean isDuplicateOrOutOfOrder(
            Long prevSeq,
            UUID prevSession,
            Instant prevTs,
            Long nextSeq,
            UUID nextSession,
            Instant nextTs,
            boolean valuesUnchanged) {
        boolean sameSession = prevSession != null && prevSession.equals(nextSession);
        if (sameSession && prevSeq != null && nextSeq != null && nextSeq <= prevSeq) {
            return true;
        }
        if (nextTs != null && prevTs != null) {
            boolean differentSession = nextSession != null && prevSession != null && !sameSession;
            if (!differentSession && nextTs.isBefore(prevTs)) {
                return true;
            }
            if (!differentSession && nextTs.equals(prevTs) && prevSeq == null && nextSeq == null && valuesUnchanged) {
                return true;
            }
        }
        return false;
    }

    private static void updateOnlineCount(ZoneAccumulator acc, boolean wasOnline, boolean isOnline) {
        if (!wasOnline && isOnline) {
            acc.onlineNodeCount += 1;
        } else if (wasOnline && !isOnline) {
            acc.onlineNodeCount = Math.max(0, acc.onlineNodeCount - 1);
        }
    }

    private static double clampNonNegative(double value) {
        return value < 0.0 ? 0.0 : value;
    }

    private static BatteryMetrics copyBatteryOnlineAndState(
            BatteryMetrics m,
            boolean online,
            boolean healthy,
            BatteryState currentState,
            BatteryState desiredState,
            String faultReason) {
        return new BatteryMetrics(
                m.deviceId(),
                m.zoneId(),
                m.enabled(),
                online,
                healthy,
                m.energyCapacityKwh(),
                m.storedEnergyKwh(),
                m.maxChargingPowerKw(),
                m.maxDischargingPowerKw(),
                m.minChargeThresholdKwh(),
                m.maxChargeThresholdKwh(),
                m.chargingEfficiency(),
                online ? m.currentChargingPowerKw() : 0.0,
                online ? m.currentDischargingPowerKw() : 0.0,
                m.temperatureC(),
                currentState,
                desiredState,
                m.lastTelemetryAt(),
                faultReason);
    }

    private static final class ZoneAccumulator {
        private final UUID zoneId;
        private final ReentrantLock lock = new ReentrantLock();
        private final Map<UUID, SolarEntry> solars = new HashMap<>();
        private final Map<UUID, MeterEntry> meters = new HashMap<>();
        private final Map<UUID, BatteryEntry> batteries = new HashMap<>();

        private double totalPowerGeneration;
        private double totalPowerConsumption;
        private double totalChargingPower;
        private double totalDischargingPower;
        private double totalStoredEnergy;
        private double totalStorageCapacity;
        private double availableChargingPower;
        private double availableDischargingPower;
        private int onlineNodeCount;
        private Instant lastUpdatedAt = Instant.now();

        private ZoneAccumulator(UUID zoneId) {
            this.zoneId = zoneId;
        }
    }

    private record SolarEntry(
            double rawPowerKw,
            double effectivePowerKw,
            boolean online,
            Long sequenceNumber,
            UUID sessionId,
            Instant timestamp) {
    }

    private record MeterEntry(
            double consumptionKw,
            boolean online,
            Long sequenceNumber,
            UUID sessionId,
            Instant timestamp) {
    }

    private record BatteryEntry(
            BatteryMetrics metrics,
            double chargingKw,
            double dischargingKw,
            double storedKwh,
            double capacityKwh,
            double availChargeKw,
            double availDischargeKw,
            Long sequenceNumber,
            UUID sessionId,
            Instant timestamp) {
    }
}
