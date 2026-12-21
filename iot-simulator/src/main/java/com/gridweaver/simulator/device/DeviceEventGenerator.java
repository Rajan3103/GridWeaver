package com.gridweaver.simulator.device;

import com.gridweaver.simulator.device.VirtualDevice.DeviceStatus;
import com.gridweaver.simulator.kafka.KafkaIoTEvent;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/**
 * Generates realistic, bounded {@link KafkaIoTEvent} payloads for {@link VirtualDevice} instances.
 */
@Component
public class DeviceEventGenerator {

    /**
     * Generates a single telemetry or fault event for the given device under the specified scenario.
     */
    public KafkaIoTEvent generateEvent(VirtualDevice device, String scenario) {
        Objects.requireNonNull(device, "device must not be null");
        String effectiveScenario = (scenario == null || scenario.isBlank()) ? "NORMAL" : scenario;

        Map<String, Object> readings = buildReadings(device);
        String eventType = device.getStatus() == DeviceStatus.FAULT ? "DEVICE_FAULT" : "SENSOR_READING";

        return new KafkaIoTEvent(
                "evt-" + UUID.randomUUID(),
                device.getDeviceId(),
                device.getZoneId(),
                eventType,
                Instant.now().toString(),
                readings,
                effectiveScenario);
    }

    private Map<String, Object> buildReadings(VirtualDevice device) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Map<String, Object> readings = new LinkedHashMap<>();
        readings.put("deviceType", device.getDeviceType().name());
        readings.put("status", device.getStatus().name());
        readings.put("latitude", device.getLatitude());
        readings.put("longitude", device.getLongitude());

        if (device.getStatus() == DeviceStatus.FAULT) {
            readings.put("power", 0.0);
            readings.put("temperature", round(random.nextDouble(65.0, 85.0)));
            return readings;
        }

        switch (device.getDeviceType()) {
            case SOLAR_NODE -> {
                readings.put("powerOutput", round(random.nextDouble(50.0, 250.0)));
                readings.put("temperature", round(random.nextDouble(25.0, 48.0)));
            }
            case BATTERY_NODE -> {
                readings.put("storedEnergy", round(random.nextDouble(40.0, 95.0)));
                readings.put("chargingPower", round(random.nextDouble(0.0, 60.0)));
                readings.put("temperature", round(random.nextDouble(22.0, 40.0)));
            }
            case SMART_METER -> {
                readings.put("powerConsumption", round(random.nextDouble(1.5, 18.0)));
                readings.put("voltage", round(random.nextDouble(225.0, 238.0)));
                readings.put("frequency", round(random.nextDouble(49.85, 50.15)));
            }
        }
        return readings;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
