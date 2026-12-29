package com.gridweaver.backend.scheduler;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Service.BatteryStateMachineService;
import com.gridweaver.backend.Service.GridBalancingService;
import com.gridweaver.backend.Service.GridZoneAggregationService;

@Component
public class GridBalancingScheduler {

    private final GridZoneAggregationService aggregationService;
    private final GridBalancingService balancingService;
    private final BatteryStateMachineService stateMachineService;
    private final GridBalancingProperties properties;
    private final ExecutorService deviceExecutor;

    public GridBalancingScheduler(
            GridZoneAggregationService aggregationService,
            GridBalancingService balancingService,
            BatteryStateMachineService stateMachineService,
            GridBalancingProperties properties,
            ExecutorService deviceExecutor) {
        this.aggregationService = aggregationService;
        this.balancingService = balancingService;
        this.stateMachineService = stateMachineService;
        this.properties = properties;
        this.deviceExecutor = deviceExecutor;
    }

    @Scheduled(fixedDelayString = "${gridweaver.balancing.evaluation-interval-ms:500}")
    public void scheduledCycle() {
        if (!properties.isSchedulerEnabled()) {
            return;
        }
        runBalancingCycle();
    }

    public void runBalancingCycle() {
        Set<UUID> dirtyZones = aggregationService.drainDirtyZones();
        if (dirtyZones.size() == 1) {
            balancingService.evaluateZone(dirtyZones.iterator().next());
        } else if (dirtyZones.size() > 1) {
            for (UUID zoneId : dirtyZones) {
                deviceExecutor.submit(() -> balancingService.evaluateZone(zoneId));
            }
        }
        stateMachineService.reconcileMismatchedStates(Instant.now());
    }
}
