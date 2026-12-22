package com.gridweaver.backend.DeviceHandling.DTO;

import java.util.UUID;

import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;

import lombok.Data;

@Data
public class SolarTelemetry {
private UUID deviceId;

private String deviceIdentifier;

private Double currentPowerOutput;

private Double totalEnergyGenerated;

private Double temperature;

private OperationalStatus operationalStatus;
}
