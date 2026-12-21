package com.gridweaver.simulator.kafka;

/**
 * Handoff boundary between the Kafka consumer and Yashwanth's backend ingestion pipeline.
 */
@FunctionalInterface
public interface KafkaIngestionBoundary {

    /**
     * Delivers a validated Kafka IoT event to the backend ingestion system.
     *
     * @param event validated event deserialized from Kafka
     */
    void onEvent(KafkaIoTEvent event);
}
