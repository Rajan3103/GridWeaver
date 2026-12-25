package com.gridweaver.simulator.kafka;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;

/**
 * Canonical Kafka event payload for GridWeaver IoT telemetry.
 */
public record KafkaIoTEvent(
        String eventId,
        String deviceId,
        String zoneId,
        String eventType,
        String timestamp,
        Map<String, Object> readings,
        String scenario) {

    /**
     * Validates that required Kafka event fields are present and {@code timestamp} is ISO-8601.
     */
    @JsonIgnore
    public boolean isValid() {
        if (isBlank(eventId) || isBlank(deviceId) || isBlank(eventType) || isBlank(timestamp)) {
            return false;
        }
        try {
            Instant.parse(timestamp);
            return true;
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
