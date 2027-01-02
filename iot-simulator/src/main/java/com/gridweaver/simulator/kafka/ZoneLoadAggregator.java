package com.gridweaver.simulator.kafka;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Aggregates validated {@link KafkaIoTEvent} telemetry per city zone ({@code A}..{@code D})
 * with duplicate/out-of-order sequence protection, producing {@code ZONE_LOADS} snapshots
 * aligned with {@code frontend/src/lib/gridMessages.js}.
 */
@Component
public class ZoneLoadAggregator {

    private final Map<String, Map<String, DeviceSnapshot>> zoneDevices = new ConcurrentHashMap<>();
    private final Map<String, Long> lastSequenceByDevice = new ConcurrentHashMap<>();

    /**
     * Records a validated event if its {@code sequenceNumber} is newer than the last seen
     * sequence for that device (events without a sequence number are always accepted).
     */
    public boolean record(KafkaIoTEvent event) {
        if (event == null || !event.isValid() || event.readings() == null) {
            return false;
        }
        String zoneId = event.zoneId();
        if (zoneId == null || zoneId.isBlank()) {
            return false;
        }

        Object seqObj = event.readings().get("sequenceNumber");
        if (seqObj instanceof Number seqNum) {
            long seq = seqNum.longValue();
            Long previous = lastSequenceByDevice.get(event.deviceId());
            if (previous != null && seq <= previous) {
                return false;
            }
            lastSequenceByDevice.put(event.deviceId(), seq);
        }

        Map<String, Object> r = event.readings();
        String deviceType = String.valueOf(r.getOrDefault("deviceType", ""));
        boolean faulted = "FAULT_EVENT".equals(event.eventType())
                || "DEVICE_FAULT".equals(event.eventType())
                || "FAULT".equalsIgnoreCase(String.valueOf(r.get("status")));

        double capacityKw = 0.0;
        double demandKw = 0.0;

        if (!faulted) {
            switch (deviceType) {
                case "SOLAR_NODE" -> capacityKw = numberValue(r.get("currentPowerOutput"));
                case "BATTERY_NODE" -> {
                    capacityKw = numberValue(r.get("currentDischargingPower"));
                    demandKw = numberValue(r.get("currentChargingPower"));
                }
                case "SMART_METER" -> demandKw = numberValue(r.get("currentPowerConsumption"));
                default -> {
                    // Unsupported device type contributes 0
                }
            }
        }

        zoneDevices
                .computeIfAbsent(zoneId, ignored -> new ConcurrentHashMap<>())
                .put(event.deviceId(), new DeviceSnapshot(round1(capacityKw), round1(demandKw), faulted));
        return true;
    }

    /**
     * Builds a {@code ZONE_LOADS} payload list with {@code id}, {@code capacityKw}, and {@code demandKw}.
     */
    public List<Map<String, Object>> toFrontendZoneLoads() {
        List<Map<String, Object>> zones = new ArrayList<>();
        zoneDevices.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    double totalCapacity = 0.0;
                    double totalDemand = 0.0;
                    for (DeviceSnapshot snapshot : entry.getValue().values()) {
                        totalCapacity += snapshot.capacityKw();
                        totalDemand += snapshot.demandKw();
                    }
                    Map<String, Object> zone = new LinkedHashMap<>();
                    zone.put("id", entry.getKey());
                    zone.put("capacityKw", round1(totalCapacity));
                    zone.put("demandKw", round1(totalDemand));
                    zones.add(zone);
                });
        return zones;
    }

    public int getFaultedCount(String zoneId) {
        Map<String, DeviceSnapshot> devices = zoneDevices.get(zoneId);
        if (devices == null) {
            return 0;
        }
        return (int) devices.values().stream().filter(DeviceSnapshot::faulted).count();
    }

    private static double numberValue(Object value) {
        return value instanceof Number number ? Math.max(0.0, number.doubleValue()) : 0.0;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private record DeviceSnapshot(double capacityKw, double demandKw, boolean faulted) {
    }
}
