package com.gridweaver.simulator.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ZoneLoadAggregatorTest {

    @Test
    void aggregatesZoneCapacityAndDemandAndIgnoresFaultedDevices() {
        ZoneLoadAggregator aggregator = new ZoneLoadAggregator();

        assertTrue(aggregator.record(new KafkaIoTEvent(
                "evt-1", "device-001", "A", "SOLAR_READING", "2026-12-30T16:00:00Z",
                Map.of("deviceType", "SOLAR_NODE", "currentPowerOutput", 4.5, "sequenceNumber", 1L),
                "NORMAL")));

        assertTrue(aggregator.record(new KafkaIoTEvent(
                "evt-2", "device-002", "A", "METER_READING", "2026-12-30T16:00:01Z",
                Map.of("deviceType", "SMART_METER", "currentPowerConsumption", 6.2, "sequenceNumber", 1L),
                "NORMAL")));

        assertTrue(aggregator.record(new KafkaIoTEvent(
                "evt-3", "device-003", "A", "FAULT_EVENT", "2026-12-30T16:00:02Z",
                Map.of("deviceType", "BATTERY_NODE", "status", "FAULT", "sequenceNumber", 1L),
                "STORM")));

        List<Map<String, Object>> loads = aggregator.toFrontendZoneLoads();
        assertEquals(1, loads.size());
        assertEquals("A", loads.get(0).get("id"));
        assertEquals(4.5, loads.get(0).get("capacityKw"));
        assertEquals(6.2, loads.get(0).get("demandKw"));
        assertEquals(1, aggregator.getFaultedCount("A"));
    }

    @Test
    void ignoresDuplicateAndOutOfOrderSequenceNumbers() {
        ZoneLoadAggregator aggregator = new ZoneLoadAggregator();

        assertTrue(aggregator.record(new KafkaIoTEvent(
                "evt-10", "device-001", "B", "SOLAR_READING", "2026-12-30T16:00:00Z",
                Map.of("deviceType", "SOLAR_NODE", "currentPowerOutput", 3.0, "sequenceNumber", 5L),
                "NORMAL")));

        assertFalse(aggregator.record(new KafkaIoTEvent(
                "evt-11", "device-001", "B", "SOLAR_READING", "2026-12-30T16:00:01Z",
                Map.of("deviceType", "SOLAR_NODE", "currentPowerOutput", 9.0, "sequenceNumber", 4L),
                "NORMAL")));

        List<Map<String, Object>> loads = aggregator.toFrontendZoneLoads();
        assertEquals(3.0, loads.get(0).get("capacityKw"));
    }
}
