package com.gridweaver.simulator.kafka;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Default {@link KafkaIngestionBoundary} implementation that records validated event metrics,
 * updates live stream snapshots, and logs storm/fault telemetry until wired directly to
 * Yashwanth's backend ingestion service.
 */
@Component
public class KafkaConsumerBridge implements KafkaIngestionBoundary {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerBridge.class);

    private final KafkaStreamSnapshotService snapshotService;
    private final AtomicLong totalEvents = new AtomicLong(0);
    private final AtomicLong stormEvents = new AtomicLong(0);

    public KafkaConsumerBridge() {
        this(new KafkaStreamSnapshotService(new ZoneLoadAggregator()));
    }

    @Autowired
    public KafkaConsumerBridge(KafkaStreamSnapshotService snapshotService) {
        this.snapshotService = Objects.requireNonNull(
                snapshotService, "snapshotService must not be null");
    }

    @Override
    public void onEvent(KafkaIoTEvent event) {
        if (event == null || !event.isValid()) {
            log.warn("Ignored invalid KafkaIoTEvent in KafkaConsumerBridge");
            return;
        }
        snapshotService.accept(event);
        long count = totalEvents.incrementAndGet();
        if ("STORM".equalsIgnoreCase(event.scenario())) {
            stormEvents.incrementAndGet();
        }
        log.debug(
                "Delivered event #{} device={} zone={} type={} scenario={}",
                count,
                event.deviceId(),
                event.zoneId(),
                event.eventType(),
                event.scenario());
    }

    public KafkaStreamSnapshotService getSnapshotService() {
        return snapshotService;
    }

    public long getTotalEvents() {
        return totalEvents.get();
    }

    public long getStormEvents() {
        return stormEvents.get();
    }
}
