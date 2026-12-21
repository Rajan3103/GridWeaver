package com.gridweaver.simulator.device;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gridweaver.simulator.device.VirtualDevice.DeviceStatus;
import com.gridweaver.simulator.kafka.KafkaIoTEvent;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DeviceSimulatorTest {

    @Test
    void registryCreatesConfigurableFleetWithUniqueIds() {
        DeviceRegistry registry = new DeviceRegistry(5);
        assertEquals(5, registry.getAllDevices().size());

        Set<String> ids = registry.getAllDevices().stream()
                .map(VirtualDevice::getDeviceId)
                .collect(Collectors.toSet());
        assertEquals(5, ids.size());
        assertTrue(registry.findById("device-001").isPresent());
        assertTrue(registry.findById("device-005").isPresent());
    }

    @Test
    void registryRejectsNonPositiveDeviceCount() {
        assertThrows(IllegalArgumentException.class, () -> new DeviceRegistry(0));
    }

    @Test
    void generatorProducesValidNormalAndFaultEvents() {
        DeviceRegistry registry = new DeviceRegistry(3);
        DeviceEventGenerator generator = new DeviceEventGenerator();

        for (VirtualDevice device : registry.getAllDevices()) {
            KafkaIoTEvent event = generator.generateEvent(device, "NORMAL");
            assertTrue(event.isValid());
            assertEquals("SENSOR_READING", event.eventType());
            assertEquals("NORMAL", event.scenario());
            assertEquals(device.getDeviceId(), event.deviceId());
        }

        VirtualDevice faulty = registry.getAllDevices().get(0);
        faulty.setStatus(DeviceStatus.FAULT);
        KafkaIoTEvent faultEvent = generator.generateEvent(faulty, "STORM");
        assertTrue(faultEvent.isValid());
        assertEquals("DEVICE_FAULT", faultEvent.eventType());
        assertEquals("STORM", faultEvent.scenario());
        assertEquals(0.0, faultEvent.readings().get("power"));
    }
}
