package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;

@Entity
public class SolarNode {

private UUID id;

private BigDecimal ratedPower;

private BigDecimal currentPowerOutput;

private BigDecimal temperature;

private BigDecimal totalEnergyGenerated;

private OperationalStatus operationalStatus;

private BigDecimal latitude;

private BigDecimal longitude;

private LocalDateTime createdAt;

private LocalDateTime updatedAt=null;

public enum OperationalStatus{
    ACTIVE,
    INACTIVE,
    FAULT
}

}
