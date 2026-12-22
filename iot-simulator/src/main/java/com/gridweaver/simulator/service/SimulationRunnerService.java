package com.gridweaver.simulator.service;

import com.gridweaver.simulator.device.DeviceEventGenerator;
import com.gridweaver.simulator.device.DeviceRegistry;
import com.gridweaver.simulator.device.VirtualDevice;
import com.gridweaver.simulator.device.VirtualDevice.DeviceStatus;
import com.gridweaver.simulator.kafka.GridWeaverKafkaProducer;
import com.gridweaver.simulator.kafka.KafkaIoTEvent;
import com.gridweaver.simulator.scenario.StormScenarioService;
import jakarta.annotation.PreDestroy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Coordinates the virtual device fleet, storm scenario state, and Kafka producer
 * at a configurable interval with start/stop lifecycle controls.
 */
@Service
public class SimulationRunnerService {

    private static final Logger log = LoggerFactory.getLogger(SimulationRunnerService.class);

    private final DeviceRegistry deviceRegistry;
    private final DeviceEventGenerator eventGenerator;
    private final StormScenarioService stormScenarioService;
    private final GridWeaverKafkaProducer kafkaProducer;
    private final long intervalMs;
    private final String sessionId = UUID.randomUUID().toString();

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong sequenceCounter = new AtomicLong(0);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private volatile ScheduledFuture<?> scheduledTask;

    public SimulationRunnerService(
            DeviceRegistry deviceRegistry,
            DeviceEventGenerator eventGenerator,
            StormScenarioService stormScenarioService,
            GridWeaverKafkaProducer kafkaProducer,
            @Value("${gridweaver.simulator.interval-ms:2000}") long intervalMs) {
        if (intervalMs <= 0) {
            throw new IllegalArgumentException("intervalMs must be greater than 0");
        }
        this.deviceRegistry = Objects.requireNonNull(deviceRegistry, "deviceRegistry must not be null");
        this.eventGenerator = Objects.requireNonNull(eventGenerator, "eventGenerator must not be null");
        this.stormScenarioService = Objects.requireNonNull(stormScenarioService, "stormScenarioService must not be null");
        this.kafkaProducer = Objects.requireNonNull(kafkaProducer, "kafkaProducer must not be null");
        this.intervalMs = intervalMs;
    }

    public synchronized void start() {
        if (running.compareAndSet(false, true)) {
            scheduledTask = scheduler.scheduleAtFixedRate(
                    this::runCycleSafely, 0, intervalMs, TimeUnit.MILLISECONDS);
            log.info("SimulationRunnerService started with intervalMs={} sessionId={}", intervalMs, sessionId);
        }
    }

    @PreDestroy
    public synchronized void stop() {
        if (running.compareAndSet(true, false) && scheduledTask != null) {
            scheduledTask.cancel(false);
            scheduledTask = null;
            log.info("SimulationRunnerService stopped");
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    public long getIntervalMs() {
        return intervalMs;
    }

    /**
     * Executes one simulation cycle across all virtual devices and publishes events to Kafka.
     *
     * @return number of events published in this cycle
     */
    public int runCycle() {
        List<VirtualDevice> devices = deviceRegistry.getAllDevices();
        String scenario = stormScenarioService.getCurrentMode().name();
        int multiplier = stormScenarioService.getVolumeMultiplier();
        int publishedCount = 0;

        for (int pass = 0; pass < multiplier; pass++) {
            for (VirtualDevice device : devices) {
                if (device.getStatus() == DeviceStatus.INACTIVE) {
                    continue;
                }
                KafkaIoTEvent baseEvent = eventGenerator.generateEvent(device, scenario);
                KafkaIoTEvent alignedEvent = enrichWithBackendMetadata(device, baseEvent);
                kafkaProducer.publishEvent(alignedEvent.deviceId(), alignedEvent);
                publishedCount++;
            }
        }
        return publishedCount;
    }

    private KafkaIoTEvent enrichWithBackendMetadata(VirtualDevice device, KafkaIoTEvent baseEvent) {
        boolean faulted = device.getStatus() == DeviceStatus.FAULT;
        String backendEventType = stormScenarioService.resolveBackendEventType(
                device.getDeviceType().name(), faulted);

        Map<String, Object> enrichedReadings = new LinkedHashMap<>(baseEvent.readings());
        enrichedReadings.put("sequenceNumber", sequenceCounter.incrementAndGet());
        enrichedReadings.put("sessionId", sessionId);
        enrichedReadings.put("zoneImpacted", stormScenarioService.isZoneImpacted(device.getZoneId()));

        return new KafkaIoTEvent(
                baseEvent.eventId(),
                baseEvent.deviceId(),
                baseEvent.zoneId(),
                backendEventType,
                baseEvent.timestamp(),
                enrichedReadings,
                baseEvent.scenario());
    }

    private void runCycleSafely() {
        try {
            runCycle();
        } catch (RuntimeException ex) {
            log.error("Simulation cycle failed: {}", ex.getMessage(), ex);
        }
    }
}
