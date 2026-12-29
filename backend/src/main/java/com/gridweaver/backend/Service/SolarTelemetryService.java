package com.gridweaver.backend.Service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gridweaver.backend.DeviceHandling.DTO.SolarTelemetry;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.Repository.SolarNodeRepository;

@Service
public class SolarTelemetryService {

    private final SolarNodeRepository solarNodeRepository;
    private final GridZoneAggregationService aggregationService;
    private final NodeCommandDispatcher commandDispatcher;

    public SolarTelemetryService(
            SolarNodeRepository solarNodeRepository,
            GridZoneAggregationService aggregationService,
            NodeCommandDispatcher commandDispatcher) {
        this.solarNodeRepository = solarNodeRepository;
        this.aggregationService = aggregationService;
        this.commandDispatcher = commandDispatcher;
    }

    public SolarNode processTelemetry(UUID deviceId, SolarTelemetry telemetry, UUID sessionId) {
        PersistedSolarUpdate update = persistSolarTelemetry(deviceId, telemetry);
        SolarNode saved = update.solarNode();

        commandDispatcher.reconcileSolarTelemetry(saved);

        if (update.zoneId() != null) {
            double power = saved.getCurrentPowerOutput() != null ? saved.getCurrentPowerOutput() : 0.0;
            boolean generatingOnline = saved.getOperationalStatus() != OperationalStatus.FAULT;
            UUID effectiveSession = telemetry.getSessionId() != null ? telemetry.getSessionId() : sessionId;
            aggregationService.recordSolarReading(
                    update.zoneId(),
                    saved.getId(),
                    power,
                    generatingOnline,
                    telemetry.getSequenceNumber(),
                    effectiveSession,
                    telemetry.getDeviceTimestamp());
        }

        return saved;
    }

    @Transactional
    protected PersistedSolarUpdate persistSolarTelemetry(UUID deviceId, SolarTelemetry telemetry) {
        SolarNode solarNode = solarNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Device not found: " + deviceId));

        solarNode.setCurrentPowerOutput(telemetry.getCurrentPowerOutput());
        solarNode.setTotalEnergyGenerated(telemetry.getTotalEnergyGenerated());
        solarNode.setTemperature(telemetry.getTemperature());
        solarNode.setOperationalStatus(telemetry.getOperationalStatus());
        solarNode.setLastSeenAt(Instant.now());

        SolarNode saved = solarNodeRepository.save(solarNode);
        UUID zoneId = saved.getGridZone() != null ? saved.getGridZone().getId() : null;
        return new PersistedSolarUpdate(saved, zoneId);
    }

    private record PersistedSolarUpdate(SolarNode solarNode, UUID zoneId) {
    }
}
