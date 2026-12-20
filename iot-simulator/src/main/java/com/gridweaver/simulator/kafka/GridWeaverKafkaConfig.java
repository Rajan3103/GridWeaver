package com.gridweaver.simulator.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Spring Kafka configuration for the GridWeaver IoT simulator module.
 * All broker, topic, and retry settings are externalized via application properties.
 */
@Configuration
@EnableKafka
public class GridWeaverKafkaConfig {

    private static final Logger log = LoggerFactory.getLogger(GridWeaverKafkaConfig.class);

    @Bean
    @ConditionalOnMissingBean
    public ObjectMapper objectMapper() {
        return new ObjectMapper();
    }

    @Bean
    public NewTopic gridWeaverIoTTopic(
            @Value("${gridweaver.kafka.topic:gridweaver.iot.events}") String topic,
            @Value("${gridweaver.kafka.partitions:3}") int partitions,
            @Value("${gridweaver.kafka.replicas:1}") int replicas) {
        return TopicBuilder.name(topic)
                .partitions(partitions)
                .replicas(replicas)
                .build();
    }

    @Bean
    @ConditionalOnMissingBean
    public DefaultErrorHandler kafkaErrorHandler(
            @Value("${gridweaver.kafka.consumer.retry-interval-ms:1000}") long retryIntervalMs,
            @Value("${gridweaver.kafka.consumer.max-retries:2}") long maxRetries) {
        FixedBackOff backOff = new FixedBackOff(retryIntervalMs, maxRetries);
        DefaultErrorHandler handler = new DefaultErrorHandler(
                (record, ex) -> log.error(
                        "Exhausted Kafka retries for topic={} key={}: {}",
                        record.topic(),
                        record.key(),
                        ex.getMessage(),
                        ex),
                backOff);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }
}
