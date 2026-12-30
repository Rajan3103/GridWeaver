package com.gridweaver.backend.DeviceHandling.DTO;

import java.time.Instant;
import java.util.UUID;

import lombok.Data;

@Data
public class SmartMeterTelemetry {
    private UUID deviceId;

    private Double currentPowerConsumption;

    private Double totalEnergyConsumed;

    private Double voltage;

    private Double current;

    private Double powerFactor;

    private Double frequency;

    private Long sequenceNumber;

    private UUID sessionId;

    private Instant deviceTimestamp;
}
