package com.gridweaver.simulator.kafka;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Maps validated {@link KafkaIoTEvent} payloads into frontend-compatible {@code NODE_UPDATES}
 * items ({@code nodeId}, {@code type}, {@code zone}, {@code lat}, {@code lng}, {@code powerKw},
 * {@code chargePct}, {@code state}, {@code timestamp}) matching {@code frontend/src/lib/gridMessages.js}.
 */
public final class GridNodeUpdateMapper {

    private GridNodeUpdateMapper() {
    }

    public static Optional<Map<String, Object>> toFrontendNodeUpdate(KafkaIoTEvent event) {
        if (event == null || !event.isValid() || event.readings() == null) {
            return Optional.empty();
        }
        Map<String, Object> readings = event.readings();
        String deviceType = String.valueOf(readings.getOrDefault("deviceType", ""));
        String frontendType = switch (deviceType) {
            case "SOLAR_NODE" -> "SOLAR";
            case "BATTERY_NODE" -> "BATTERY";
            default -> null;
        };
        if (frontendType == null) {
            return Optional.empty();
        }

        boolean faulted = "FAULT_EVENT".equals(event.eventType())
                || "DEVICE_FAULT".equals(event.eventType())
                || "FAULT".equalsIgnoreCase(String.valueOf(readings.get("status")));

        String state;
        double powerKw;
        Double chargePct = null;

        if ("SOLAR".equals(frontendType)) {
            state = faulted ? "FAULT" : "GENERATING";
            powerKw = faulted ? 0.0 : numberValue(readings.get("currentPowerOutput"), 0.0);
        } else {
            chargePct = numberValue(readings.get("storedEnergyKw"), 50.0);
            if (faulted) {
                state = "FAULT";
                powerKw = 0.0;
            } else {
                String batteryState = String.valueOf(readings.getOrDefault("batteryState", "IDLE"));
                state = switch (batteryState) {
                    case "CHARGING" -> "CHARGING";
                    case "DISCHARGING" -> "DISCHARGING";
                    default -> "IDLE";
                };
                powerKw = switch (state) {
                    case "CHARGING" -> -Math.abs(numberValue(readings.get("currentChargingPower"), 0.0));
                    case "DISCHARGING" -> Math.abs(numberValue(readings.get("currentDischargingPower"), 0.0));
                    default -> 0.0;
                };
            }
        }

        Map<String, Object> node = new LinkedHashMap<>();
        node.put("nodeId", event.deviceId());
        node.put("type", frontendType);
        node.put("zone", event.zoneId());
        node.put("lat", numberValue(readings.get("latitude"), 12.97));
        node.put("lng", numberValue(readings.get("longitude"), 77.59));
        node.put("powerKw", powerKw);
        node.put("chargePct", chargePct);
        node.put("state", state);
        node.put("timestamp", event.timestamp());
        return Optional.of(node);
    }

    private static double numberValue(Object value, double fallback) {
        return value instanceof Number number ? number.doubleValue() : fallback;
    }
}
