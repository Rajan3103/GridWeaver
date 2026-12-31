package com.gridweaver.simulator.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KafkaStreamSnapshotServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void buildsNodeUpdatesAndZoneLoadsMessagesFromKafkaEvents() {
        ZoneLoadAggregator aggregator = new ZoneLoadAggregator();
        KafkaStreamSnapshotService snapshotService = new KafkaStreamSnapshotService(aggregator);

        KafkaIoTEvent solarEvent = new KafkaIoTEvent(
                "evt-301",
                "device-001",
                "A",
                "SOLAR_READING",
                "2026-12-31T15:00:00Z",
                Map.of(
                        "deviceType", "SOLAR_NODE",
                        "status", "ACTIVE",
                        "latitude", 12.98,
                        "longitude", 77.58,
                        "currentPowerOutput", 4.2,
                        "sequenceNumber", 1L),
                "NORMAL");

        KafkaIoTEvent batteryEvent = new KafkaIoTEvent(
                "evt-302",
                "device-002",
                "A",
                "BATTERY_READING",
                "2026-12-31T15:00:01Z",
                Map.of(
                        "deviceType", "BATTERY_NODE",
                        "status", "ACTIVE",
                        "latitude", 12.982,
                        "longitude", 77.582,
                        "storedEnergyKw", 65.0,
                        "currentChargingPower", 2.0,
                        "batteryState", "CHARGING",
                        "sequenceNumber", 1L),
                "NORMAL");

        assertTrue(snapshotService.accept(solarEvent));
        assertTrue(snapshotService.accept(batteryEvent));
        assertEquals(2, snapshotService.getTrackedNodeCount());

        Map<String, Object> nodeUpdates = snapshotService.buildNodeUpdatesMessage();
        assertEquals("NODE_UPDATES", nodeUpdates.get("type"));
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) nodeUpdates.get("nodes");
        assertEquals(2, nodes.size());
        assertEquals("GENERATING", nodes.get(0).get("state"));
        assertEquals("CHARGING", nodes.get(1).get("state"));

        Map<String, Object> zoneLoads = snapshotService.buildZoneLoadsMessage();
        assertEquals("ZONE_LOADS", zoneLoads.get("type"));
        List<Map<String, Object>> zones = (List<Map<String, Object>>) zoneLoads.get("zones");
        assertEquals(1, zones.size());
        assertEquals("A", zones.get(0).get("id"));
        assertEquals(4.2, zones.get(0).get("capacityKw"));
        assertEquals(2.0, zones.get(0).get("demandKw"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void updatesNodeToFaultOnStormAndRejectsOutOfOrderSequence() {
        ZoneLoadAggregator aggregator = new ZoneLoadAggregator();
        KafkaStreamSnapshotService snapshotService = new KafkaStreamSnapshotService(aggregator);

        KafkaIoTEvent activeSolar = new KafkaIoTEvent(
                "evt-401",
                "device-001",
                "B",
                "SOLAR_READING",
                "2026-12-31T15:00:00Z",
                Map.of(
                        "deviceType", "SOLAR_NODE",
                        "status", "ACTIVE",
                        "latitude", 12.98,
                        "longitude", 77.60,
                        "currentPowerOutput", 3.5,
                        "sequenceNumber", 2L),
                "NORMAL");
        assertTrue(snapshotService.accept(activeSolar));

        // Stale sequence 1 should be ignored
        KafkaIoTEvent staleSolar = new KafkaIoTEvent(
                "evt-400",
                "device-001",
                "B",
                "SOLAR_READING",
                "2026-12-31T14:59:59Z",
                Map.of(
                        "deviceType", "SOLAR_NODE",
                        "status", "ACTIVE",
                        "latitude", 12.98,
                        "longitude", 77.60,
                        "currentPowerOutput", 1.0,
                        "sequenceNumber", 1L),
                "NORMAL");
        assertFalse(snapshotService.accept(staleSolar));

        // Newer fault event should transition node state to FAULT
        KafkaIoTEvent faultSolar = new KafkaIoTEvent(
                "evt-402",
                "device-001",
                "B",
                "FAULT_EVENT",
                "2026-12-31T15:00:05Z",
                Map.of(
                        "deviceType", "SOLAR_NODE",
                        "status", "FAULT",
                        "latitude", 12.98,
                        "longitude", 77.60,
                        "currentPowerOutput", 0.0,
                        "sequenceNumber", 3L),
                "STORM");
        assertTrue(snapshotService.accept(faultSolar));

        List<Map<String, Object>> nodes =
                (List<Map<String, Object>>) snapshotService.buildNodeUpdatesMessage().get("nodes");
        assertEquals("FAULT", nodes.get(0).get("state"));
        assertEquals(0.0, nodes.get(0).get("powerKw"));
    }
}
