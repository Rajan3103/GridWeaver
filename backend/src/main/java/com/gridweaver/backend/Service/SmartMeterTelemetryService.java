package com.gridweaver.backend.Service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.DeviceHandling.DTO.SmartMeterTelemetry;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.Repository.SmartMeterRepository;

@Service
public class SmartMeterTelemetryService {

    private final SmartMeterRepository smartMeterRepository;
    private final GridZoneAggregationService aggregationService;
    private final NodeCommandDispatcher commandDispatcher;
    private final GridBalancingProperties properties;

    public SmartMeterTelemetryService(
            SmartMeterRepository smartMeterRepository,
            GridZoneAggregationService aggregationService,
            NodeCommandDispatcher commandDispatcher,
            GridBalancingProperties properties) {
        this.smartMeterRepository = smartMeterRepository;
        this.aggregationService = aggregationService;
        this.commandDispatcher = commandDispatcher;
        this.properties = properties;
    }

    public SmartMeter processTelemetry(UUID deviceId, SmartMeterTelemetry telemetry, UUID sessionId) {
        PersistedMeterUpdate update = persistSmartMeterTelemetry(deviceId, telemetry);
        SmartMeter saved = update.smartMeter();

        commandDispatcher.reconcileSmartMeterTelemetry(saved);

        if (update.zoneId() != null) {
            double demand = saved.getCurrentPowerConsumption() != null ? saved.getCurrentPowerConsumption() : 0.0;
            UUID effectiveSession = telemetry.getSessionId() != null ? telemetry.getSessionId() : sessionId;
            boolean accepted = aggregationService.recordSmartMeterReading(
                    update.zoneId(),
                    saved.getId(),
                    demand,
                    true,
                    telemetry.getSequenceNumber(),
                    effectiveSession,
                    telemetry.getDeviceTimestamp());
            if (accepted && update.previousDemand() != null
                    && Math.abs(demand - update.previousDemand()) >= properties.getSignificantDeltaKw()) {
                aggregationService.markZoneDirty(update.zoneId());
            }
        }

        return saved;
    }

    @Transactional
    protected PersistedMeterUpdate persistSmartMeterTelemetry(UUID deviceId, SmartMeterTelemetry telemetry) {
        SmartMeter smartMeter = smartMeterRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Device not found: " + deviceId));

        Double previousDemand = smartMeter.getCurrentPowerConsumption();
        smartMeter.setCurrentPowerConsumption(telemetry.getCurrentPowerConsumption());
        smartMeter.setTotalEnergyConsumed(telemetry.getTotalEnergyConsumed());
        smartMeter.setVoltage(telemetry.getVoltage());
        smartMeter.setCurrent(telemetry.getCurrent());
        smartMeter.setPowerFactor(telemetry.getPowerFactor());
        smartMeter.setFrequency(telemetry.getFrequency());
        smartMeter.setLastSeenAt(Instant.now());

        SmartMeter saved = smartMeterRepository.save(smartMeter);
        UUID zoneId = saved.getGridZone() != null ? saved.getGridZone().getId() : null;
        return new PersistedMeterUpdate(saved, zoneId, previousDemand);
    }

    private record PersistedMeterUpdate(SmartMeter smartMeter, UUID zoneId, Double previousDemand) {
    }
}
