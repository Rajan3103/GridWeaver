package com.gridweaver.simulator.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

class GridWeaverKafkaTest {

    private static final String TOPIC = "gridweaver.iot.events";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void producerPublishesSerializedEventWithDeviceKey() throws Exception {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        SendResult<String, String> sendResult = mock(SendResult.class);
        when(sendResult.getRecordMetadata())
                .thenReturn(new RecordMetadata(new TopicPartition(TOPIC, 0), 0L, 0, 0L, 0, 0));

        Map<String, Object> event = Map.of(
                "deviceId", "device-001",
                "eventType", "SENSOR_READING",
                "timestamp", "2026-12-19T16:00:00Z");
        String expectedJson = objectMapper.writeValueAsString(event);

        when(kafkaTemplate.send(eq(TOPIC), eq("device-001"), eq(expectedJson)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        GridWeaverKafkaProducer producer = new GridWeaverKafkaProducer(kafkaTemplate, objectMapper, TOPIC);
        SendResult<String, String> result = producer.publishEvent("device-001", event).get();

        assertEquals(0, result.getRecordMetadata().partition());
        verify(kafkaTemplate).send(TOPIC, "device-001", expectedJson);
    }

    @Test
    @SuppressWarnings("unchecked")
    void producerRejectsBlankDeviceIdOrNullEvent() {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        GridWeaverKafkaProducer producer = new GridWeaverKafkaProducer(kafkaTemplate, objectMapper, TOPIC);

        assertThrows(IllegalArgumentException.class, () -> producer.publishEvent(" ", Map.of("a", 1)));
        assertThrows(IllegalArgumentException.class, () -> producer.publishEvent("device-001", null));
    }

    @Test
    void consumerForwardsValidEventAndSkipsMalformedOrIncompleteMessages() {
        List<JsonNode> received = new ArrayList<>();
        GridWeaverKafkaConsumer consumer = new GridWeaverKafkaConsumer(objectMapper, (Consumer<JsonNode>) received::add);

        String validJson = """
                {
                  "deviceId": "device-001",
                  "eventType": "SENSOR_READING",
                  "timestamp": "2026-12-19T16:00:00Z",
                  "scenario": "NORMAL"
                }
                """;

        consumer.consumeEvent(validJson, "device-001");
        consumer.consumeEvent("{not-valid-json", "device-002");
        consumer.consumeEvent("{\"deviceId\":\"device-003\"}", "device-003");
        consumer.consumeEvent("   ", "device-004");

        assertEquals(1, received.size());
        assertEquals("device-001", received.get(0).get("deviceId").asText());
    }

    @Test
    void consumerStopsAcceptingEventsAfterShutdown() {
        List<JsonNode> received = new ArrayList<>();
        GridWeaverKafkaConsumer consumer = new GridWeaverKafkaConsumer(objectMapper, (Consumer<JsonNode>) received::add);

        assertTrue(consumer.isAcceptingEvents());
        consumer.shutdown();
        assertFalse(consumer.isAcceptingEvents());

        consumer.consumeEvent(
                "{\"deviceId\":\"device-001\",\"eventType\":\"SENSOR_READING\",\"timestamp\":\"2026-12-19T16:00:00Z\"}",
                "device-001");
        assertTrue(received.isEmpty());
    }

    @Test
    void kafkaIoTEventValidatesRequiredFieldsAndTimestamp() {
        KafkaIoTEvent valid = new KafkaIoTEvent(
                "evt-001",
                "device-001",
                "zone-01",
                "SENSOR_READING",
                "2026-12-20T12:30:00Z",
                Map.of("temperature", 28.5, "power", 120.5),
                "NORMAL");
        assertTrue(valid.isValid());

        KafkaIoTEvent invalidTimestamp = new KafkaIoTEvent(
                "evt-002",
                "device-001",
                "zone-01",
                "SENSOR_READING",
                "not-a-timestamp",
                Map.of(),
                "NORMAL");
        assertFalse(invalidTimestamp.isValid());

        KafkaIoTEvent missingDeviceId = new KafkaIoTEvent(
                "evt-003",
                " ",
                "zone-01",
                "SENSOR_READING",
                "2026-12-20T12:30:00Z",
                Map.of(),
                "NORMAL");
        assertFalse(missingDeviceId.isValid());
    }

    @Test
    void kafkaConfigCreatesTopicAndIngestionBoundaryReceivesEvent() {
        GridWeaverKafkaConfig config = new GridWeaverKafkaConfig();
        NewTopic topic = config.gridWeaverIoTTopic(TOPIC, 3, 1);

        assertEquals(TOPIC, topic.name());
        assertEquals(3, topic.numPartitions());
        assertEquals((short) 1, topic.replicationFactor());

        List<KafkaIoTEvent> ingested = new ArrayList<>();
        KafkaIngestionBoundary boundary = ingested::add;
        KafkaIoTEvent event = new KafkaIoTEvent(
                "evt-010",
                "device-010",
                "zone-02",
                "SENSOR_READING",
                "2026-12-20T12:30:00Z",
                Map.of("power", 95.0),
                "NORMAL");

        boundary.onEvent(event);
        assertEquals(1, ingested.size());
        assertEquals("evt-010", ingested.get(0).eventId());
    }

    @Test
    void kafkaConsumerBridgeTracksNormalAndStormEvents() {
        KafkaConsumerBridge bridge = new KafkaConsumerBridge();

        KafkaIoTEvent normalEvent = new KafkaIoTEvent(
                "evt-100",
                "device-001",
                "A",
                "SOLAR_READING",
                "2026-12-23T15:00:00Z",
                Map.of("powerOutput", 110.0),
                "NORMAL");
        KafkaIoTEvent stormEvent = new KafkaIoTEvent(
                "evt-101",
                "device-002",
                "B",
                "FAULT_EVENT",
                "2026-12-23T15:00:05Z",
                Map.of("power", 0.0),
                "STORM");
        KafkaIoTEvent invalidEvent = new KafkaIoTEvent(
                "",
                "device-003",
                "C",
                "SOLAR_READING",
                "2026-12-23T15:00:05Z",
                Map.of(),
                "NORMAL");

        bridge.onEvent(normalEvent);
        bridge.onEvent(stormEvent);
        bridge.onEvent(invalidEvent);

        assertEquals(2, bridge.getTotalEvents());
        assertEquals(1, bridge.getStormEvents());
    }

    @Test
    void nodeUpdateMapperConvertsSolarAndBatteryEventsToFrontendFormat() {
        KafkaIoTEvent solarEvent = new KafkaIoTEvent(
                "evt-201",
                "device-001",
                "A",
                "SOLAR_READING",
                "2026-12-27T11:00:00Z",
                Map.of(
                        "deviceType", "SOLAR_NODE",
                        "status", "ACTIVE",
                        "latitude", 12.98,
                        "longitude", 77.58,
                        "currentPowerOutput", 3.5),
                "NORMAL");
        Map<String, Object> solarNode = GridNodeUpdateMapper.toFrontendNodeUpdate(solarEvent).orElseThrow();
        assertEquals("SOLAR", solarNode.get("type"));
        assertEquals("GENERATING", solarNode.get("state"));
        assertEquals(3.5, solarNode.get("powerKw"));
        assertNull(solarNode.get("chargePct"));

        KafkaIoTEvent batteryEvent = new KafkaIoTEvent(
                "evt-202",
                "device-002",
                "B",
                "BATTERY_READING",
                "2026-12-27T11:00:00Z",
                Map.of(
                        "deviceType", "BATTERY_NODE",
                        "status", "ACTIVE",
                        "latitude", 12.98,
                        "longitude", 77.60,
                        "storedEnergyKw", 72.0,
                        "currentChargingPower", 2.5,
                        "batteryState", "CHARGING"),
                "NORMAL");
        Map<String, Object> batteryNode = GridNodeUpdateMapper.toFrontendNodeUpdate(batteryEvent).orElseThrow();
        assertEquals("BATTERY", batteryNode.get("type"));
        assertEquals("CHARGING", batteryNode.get("state"));
        assertEquals(-2.5, batteryNode.get("powerKw"));
        assertEquals(72.0, batteryNode.get("chargePct"));
    }
}
