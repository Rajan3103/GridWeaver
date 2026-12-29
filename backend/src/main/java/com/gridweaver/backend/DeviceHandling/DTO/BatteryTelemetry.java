package com.gridweaver.backend.DeviceHandling.DTO;

import java.time.Instant;
import java.util.UUID;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;

import lombok.Data;

@Data
public class BatteryTelemetry {

    private UUID deviceId;

    private Double storedEnergyKw;

    private Double currentChargingPower;

    private Double currentDischargingPower;

    private Double totalEnergyCharged;

    private Double totalEnergyDischarged;

    private BatteryState currentState;

    private Double temperature;

    private Boolean fault;

    private String faultReason;

    private Long sequenceNumber;

    private UUID sessionId;

    private Instant deviceTimestamp;
}
