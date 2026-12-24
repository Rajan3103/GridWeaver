package com.gridweaver.simulator.device;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gridweaver.simulator.device.VirtualDevice.DeviceStatus;
import com.gridweaver.simulator.kafka.GridWeaverKafkaProducer;
import com.gridweaver.simulator.kafka.KafkaIoTEvent;
import com.gridweaver.simulator.scenario.StormScenarioService;
import com.gridweaver.simulator.scenario.StormScenarioService.ScenarioMode;
import com.gridweaver.simulator.service.SimulationRunnerService;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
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

    @Test
    void stormScenarioTransitionsBetweenNormalStormAndRecovery() {
        StormScenarioService stormService = new StormScenarioService();
        assertEquals(ScenarioMode.NORMAL, stormService.getCurrentMode());
        assertEquals(1, stormService.getVolumeMultiplier());
        assertFalse(stormService.isZoneImpacted("zone-01"));

        stormService.activateStorm(Set.of("zone-01", "A"));
        assertEquals(ScenarioMode.STORM, stormService.getCurrentMode());
        assertEquals(2, stormService.getVolumeMultiplier());
        assertTrue(stormService.isZoneImpacted("zone-01"));
        assertFalse(stormService.isZoneImpacted("zone-02"));

        stormService.startRecovery();
        assertEquals(ScenarioMode.RECOVERY, stormService.getCurrentMode());
        assertEquals(1, stormService.getVolumeMultiplier());

        stormService.restoreNormal();
        assertEquals(ScenarioMode.NORMAL, stormService.getCurrentMode());
        assertTrue(stormService.getAffectedZones().isEmpty());
    }

    @Test
    void simulationRunnerPublishesAlignedEventsAndSupportsStormVolume() {
        DeviceRegistry registry = new DeviceRegistry(3);
        DeviceEventGenerator generator = new DeviceEventGenerator();
        StormScenarioService stormService = new StormScenarioService();
        GridWeaverKafkaProducer producer = mock(GridWeaverKafkaProducer.class);
        when(producer.publishEvent(anyString(), any())).thenReturn(CompletableFuture.completedFuture(null));

        SimulationRunnerService runner = new SimulationRunnerService(
                registry, generator, stormService, producer, 1000L);

        int normalPublished = runner.runCycle();
        assertEquals(3, normalPublished);

        stormService.activateStorm(Set.of("zone-01"));
        int stormPublished = runner.runCycle();
        assertEquals(6, stormPublished);
        verify(producer, times(9)).publishEvent(anyString(), any(KafkaIoTEvent.class));

        runner.start();
        assertTrue(runner.isRunning());
        runner.stop();
        assertFalse(runner.isRunning());
    }

    @Test
    void devicesAreAssignedWithinFrontendCityZones() {
        DeviceRegistry registry = new DeviceRegistry(8);
        for (VirtualDevice device : registry.getAllDevices()) {
            CityZone zone = CityZone.valueOf(device.getZoneId());
            assertTrue(device.getLatitude() >= zone.getMinLat() && device.getLatitude() <= zone.getMaxLat());
            assertTrue(device.getLongitude() >= zone.getMinLng() && device.getLongitude() <= zone.getMaxLng());
        }
    }
}
