package com.gridweaver.simulator.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gridweaver.simulator.device.DeviceRegistry;
import com.gridweaver.simulator.device.VirtualDevice;
import com.gridweaver.simulator.device.VirtualDevice.DeviceStatus;
import com.gridweaver.simulator.kafka.GridWeaverKafkaConsumer;
import com.gridweaver.simulator.kafka.KafkaConsumerBridge;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StormDisruptionTest {

    @Test
    void stormDisruptionFaultsOnlyImpactedZonesAndRecoversOnRestore() {
        DeviceRegistry registry = new DeviceRegistry(8);
        StormScenarioService stormService = new StormScenarioService();
        StormDisruptionEngine engine = new StormDisruptionEngine(registry, stormService);

        // No disruptions in NORMAL mode
        assertTrue(engine.applyStormDisruptions(3).isEmpty());

        // Activate storm only in zone A
        stormService.activateStorm(Set.of("A"));
        List<String> faulted = engine.applyStormDisruptions(2);
        assertEquals(2, faulted.size());
        for (String id : faulted) {
            VirtualDevice device = registry.findById(id).orElseThrow();
            assertEquals("A", device.getZoneId());
            assertEquals(DeviceStatus.FAULT, device.getStatus());
        }

        // Recovery restores all faulted devices to ACTIVE
        stormService.startRecovery();
        List<String> recovered = engine.recoverFaultedDevices();
        assertEquals(2, recovered.size());
        assertTrue(registry.getAllDevices().stream()
                .allMatch(device -> device.getStatus() == DeviceStatus.ACTIVE));
    }

    @Test
    void consumerForwardsValidatedEventToKafkaConsumerBridge() {
        ObjectMapper objectMapper = new ObjectMapper();
        KafkaConsumerBridge bridge = new KafkaConsumerBridge();
        GridWeaverKafkaConsumer consumer = new GridWeaverKafkaConsumer(objectMapper, bridge);

        String stormPayload = """
                {
                  "eventId": "evt-900",
                  "deviceId": "device-001",
                  "zoneId": "A",
                  "eventType": "FAULT_EVENT",
                  "timestamp": "2026-12-24T16:00:00Z",
                  "readings": {"power": 0.0, "temperature": 76.2},
                  "scenario": "STORM"
                }
                """;

        consumer.consumeEvent(stormPayload, "device-001");
        assertEquals(1, bridge.getTotalEvents());
        assertEquals(1, bridge.getStormEvents());
    }
}
