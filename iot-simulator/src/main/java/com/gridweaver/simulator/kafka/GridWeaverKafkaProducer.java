package com.gridweaver.simulator.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

/**
 * Publishes simulated GridWeaver IoT device events to the configured Kafka topic.
 */
@Component
public class GridWeaverKafkaProducer {

    private static final Logger log = LoggerFactory.getLogger(GridWeaverKafkaProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;

    public GridWeaverKafkaProducer(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${gridweaver.kafka.topic:gridweaver.iot.events}") String topic) {
        this.kafkaTemplate = Objects.requireNonNull(kafkaTemplate, "kafkaTemplate must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("Kafka topic must not be blank");
        }
        this.topic = topic;
    }

    /**
     * Serializes and publishes an IoT event keyed by {@code deviceId}.
     *
     * @param deviceId unique device identifier used as the Kafka partition key
     * @param event event object or pre-serialized JSON payload
     * @return future completing with the Kafka {@link SendResult}
     */
    public CompletableFuture<SendResult<String, String>> publishEvent(String deviceId, Object event) {
        if (deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("deviceId must not be blank");
        }
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }

        String payload = serializeEvent(event);
        CompletableFuture<SendResult<String, String>> future = kafkaTemplate.send(topic, deviceId, payload);

        return future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish event for device={} to topic={}: {}", deviceId, topic, ex.getMessage(), ex);
            } else if (result != null && result.getRecordMetadata() != null) {
                log.debug(
                        "Published event for device={} to topic={} partition={} offset={}",
                        deviceId,
                        topic,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }

    private String serializeEvent(Object event) {
        if (event instanceof String rawJson) {
            if (rawJson.isBlank()) {
                throw new IllegalArgumentException("JSON event payload must not be blank");
            }
            return rawJson;
        }
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize IoT event to JSON", ex);
        }
    }

    public String getTopic() {
        return topic;
    }
}
