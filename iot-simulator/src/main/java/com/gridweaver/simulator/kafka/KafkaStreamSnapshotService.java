package com.gridweaver.simulator.kafka;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Maintains latest node states and zone load snapshots from validated {@link KafkaIoTEvent}s,
 * producing {@code NODE_UPDATES} and {@code ZONE_LOADS} payloads matching
 * {@code frontend/src/lib/gridMessages.js} and {@code frontend/src/lib/gridStore.js}.
 */
@Service
public class KafkaStreamSnapshotService {

    private final ZoneLoadAggregator zoneLoadAggregator;
    private final Map<String, Map<String, Object>> latestNodesById = new ConcurrentHashMap<>();

    public KafkaStreamSnapshotService(ZoneLoadAggregator zoneLoadAggregator) {
        this.zoneLoadAggregator = Objects.requireNonNull(
                zoneLoadAggregator, "zoneLoadAggregator must not be null");
    }

    /**
     * Records a validated event into both the zone load aggregator and the latest node state map.
     *
     * @return {@code true} if the event was accepted (not duplicate/out-of-order or invalid)
     */
    public boolean accept(KafkaIoTEvent event) {
        if (!zoneLoadAggregator.record(event)) {
            return false;
        }
        GridNodeUpdateMapper.toFrontendNodeUpdate(event)
                .ifPresent(node -> latestNodesById.put(event.deviceId(), node));
        return true;
    }

    /**
     * Builds a frontend-compatible {@code NODE_UPDATES} message map.
     */
    public Map<String, Object> buildNodeUpdatesMessage() {
        List<Map<String, Object>> nodes = new ArrayList<>();
        latestNodesById.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> nodes.add(entry.getValue()));

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("type", "NODE_UPDATES");
        message.put("nodes", nodes);
        return message;
    }

    /**
     * Builds a frontend-compatible {@code ZONE_LOADS} message map.
     */
    public Map<String, Object> buildZoneLoadsMessage() {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("type", "ZONE_LOADS");
        message.put("zones", zoneLoadAggregator.toFrontendZoneLoads());
        return message;
    }

    public int getTrackedNodeCount() {
        return latestNodesById.size();
    }
}
