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
 * Generates realistic, bounded {@link KafkaIoTEvent} payloads for {@link VirtualDevice} instances
 * aligned with Yashwanth's backend telemetry DTOs and Karthig's frontend node fields.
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
            readings.put("currentPowerOutput", 0.0);
            readings.put("temperature", round(random.nextDouble(65.0, 85.0)));
            return readings;
        }

        switch (device.getDeviceType()) {
            case SOLAR_NODE -> {
                double output = round(random.nextDouble(1.0, 5.0));
                readings.put("powerOutput", output);
                readings.put("currentPowerOutput", output);
                readings.put("totalEnergyGenerated", round(random.nextDouble(100.0, 950.0)));
                readings.put("operationalStatus", "ACTIVE");
                readings.put("temperature", round(random.nextDouble(25.0, 48.0)));
            }
            case BATTERY_NODE -> {
                boolean charging = random.nextBoolean();
                double chargePct = round(random.nextDouble(35.0, 95.0));
                double chargingPower = charging ? round(random.nextDouble(0.5, 5.0)) : 0.0;
                double dischargingPower = charging ? 0.0 : round(random.nextDouble(0.5, 5.0));
                readings.put("storedEnergy", chargePct);
                readings.put("storedEnergyKw", chargePct);
                readings.put("chargingPower", chargingPower);
                readings.put("currentChargingPower", chargingPower);
                readings.put("currentDischargingPower", dischargingPower);
                readings.put("batteryState", charging ? "CHARGING" : "DISCHARGING");
                readings.put("temperature", round(random.nextDouble(22.0, 40.0)));
            }
            case SMART_METER -> {
                double consumption = round(random.nextDouble(1.5, 18.0));
                readings.put("powerConsumption", consumption);
                readings.put("currentPowerConsumption", consumption);
                readings.put("totalEnergyConsumed", round(random.nextDouble(200.0, 2400.0)));
                readings.put("voltage", round(random.nextDouble(225.0, 238.0)));
                readings.put("current", round(consumption * 1000.0 / 230.0));
                readings.put("powerFactor", round(random.nextDouble(0.92, 0.99)));
                readings.put("frequency", round(random.nextDouble(49.85, 50.15)));
            }
        }
        return readings;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
