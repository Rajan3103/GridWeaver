package com.gridweaver.simulator.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Consumes GridWeaver IoT events from Kafka, validates payloads, and forwards
 * valid events to the configured backend ingestion handler.
 */
@Component
public class GridWeaverKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(GridWeaverKafkaConsumer.class);
    private static final List<String> REQUIRED_FIELDS = List.of("deviceId", "eventType", "timestamp");

    private final ObjectMapper objectMapper;
    private final Consumer<JsonNode> ingestionHandler;
    private final AtomicBoolean acceptingEvents = new AtomicBoolean(true);

    public GridWeaverKafkaConsumer(ObjectMapper objectMapper) {
        this(objectMapper, (Consumer<JsonNode>) event ->
                log.debug("Validated IoT event for device={}", event.path("deviceId").asText()));
    }

    @Autowired
    public GridWeaverKafkaConsumer(ObjectMapper objectMapper, KafkaIngestionBoundary ingestionBoundary) {
        this(objectMapper, (Consumer<JsonNode>) node -> {
            KafkaIoTEvent event = objectMapper.convertValue(node, KafkaIoTEvent.class);
            if (event.isValid()) {
                ingestionBoundary.onEvent(event);
            } else {
                log.warn("Event failed KafkaIoTEvent validation for device={}", node.path("deviceId").asText());
            }
        });
    }

    public GridWeaverKafkaConsumer(ObjectMapper objectMapper, Consumer<JsonNode> ingestionHandler) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.ingestionHandler = Objects.requireNonNull(ingestionHandler, "ingestionHandler must not be null");
    }

    /**
     * Receives a raw JSON event from Kafka, validates required fields, and forwards
     * valid events to the backend ingestion boundary.
     */
    @KafkaListener(
            topics = "${gridweaver.kafka.topic:gridweaver.iot.events}",
            groupId = "${spring.kafka.consumer.group-id:gridweaver-iot-consumer-group}")
    public void consumeEvent(
            @Payload(required = false) String payload,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key) {
        if (!acceptingEvents.get()) {
            log.warn("Consumer is shutting down; skipping event for key={}", key);
            return;
        }
        if (payload == null || payload.isBlank()) {
            log.warn("Received empty or null Kafka payload for key={}; ignoring", key);
            return;
        }

        JsonNode eventNode = parseAndValidate(payload, key);
        if (eventNode == null) {
            return;
        }

        try {
            ingestionHandler.accept(eventNode);
        } catch (RuntimeException ex) {
            log.error(
                    "Backend ingestion handler failed for device={} key={}: {}",
                    eventNode.path("deviceId").asText(),
                    key,
                    ex.getMessage(),
                    ex);
        }
    }

    /**
     * Parses and validates an incoming JSON payload.
     *
     * @return parsed {@link JsonNode} if valid, or {@code null} when malformed/incomplete
     */
    JsonNode parseAndValidate(String payload, String key) {
        final JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (JsonProcessingException ex) {
            log.warn("Malformed JSON payload for key={}: {}", key, ex.getMessage());
            return null;
        }

        if (root == null || !root.isObject()) {
            log.warn("Expected JSON object payload for key={}", key);
            return null;
        }

        for (String field : REQUIRED_FIELDS) {
            JsonNode value = root.get(field);
            if (value == null || value.isNull() || value.asText().isBlank()) {
                log.warn("Missing required field '{}' in event for key={}", field, key);
                return null;
            }
        }
        return root;
    }

    @PreDestroy
    public void shutdown() {
        acceptingEvents.set(false);
        log.info("GridWeaverKafkaConsumer stopped accepting new events for graceful shutdown");
    }

    public boolean isAcceptingEvents() {
        return acceptingEvents.get();
    }
}
