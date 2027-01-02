package com.gridweaver.simulator.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gridweaver.simulator.device.DeviceEventGenerator;
import com.gridweaver.simulator.device.DeviceRegistry;
import com.gridweaver.simulator.device.VirtualDevice;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(properties = {
    "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
    "spring.kafka.consumer.auto-offset-reset=earliest",
    "gridweaver.kafka.topic=gridweaver.iot.events.it",
    "gridweaver.kafka.partitions=1",
    "gridweaver.simulator.auto-start=false"
})
@EmbeddedKafka(partitions = 1, topics = "gridweaver.iot.events.it")
@DirtiesContext
class KafkaEmbeddedIntegrationTest {

    @Autowired
    private KafkaListenerEndpointRegistry listenerEndpointRegistry;

    @Autowired
    private GridWeaverKafkaProducer producer;

    @Autowired
    private KafkaConsumerBridge consumerBridge;

    @Autowired
    private DeviceRegistry deviceRegistry;

    @Autowired
    private DeviceEventGenerator eventGenerator;

    @Test
    void producerPublishesAndConsumerReceivesEventThroughEmbeddedKafka() throws Exception {
        for (MessageListenerContainer container : listenerEndpointRegistry.getListenerContainers()) {
            ContainerTestUtils.waitForAssignment(container, 1);
        }

        long initialCount = consumerBridge.getTotalEvents();
        VirtualDevice device = deviceRegistry.getAllDevices().get(0);
        KafkaIoTEvent event = eventGenerator.generateEvent(device, "STORM");

        producer.publishEvent(device.getDeviceId(), event).get(10, TimeUnit.SECONDS);

        long deadline = System.currentTimeMillis() + Duration.ofSeconds(15).toMillis();
        while (consumerBridge.getTotalEvents() <= initialCount && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }

        assertEquals(initialCount + 1, consumerBridge.getTotalEvents());
        assertTrue(consumerBridge.getStormEvents() >= 1);
        assertTrue(consumerBridge.getSnapshotService().getTrackedNodeCount() >= 1);
        assertEquals("ZONE_LOADS", consumerBridge.getSnapshotService().buildZoneLoadsMessage().get("type"));
    }
}
