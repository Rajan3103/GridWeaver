package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import lombok.Data;
@Data
@Entity
public class SolarNode extends GridNode {

private UUID id;

private Double ratedPower;

private Double currentPowerOutput;

private Double temperature;

private Double totalEnergyGenerated;

private OperationalStatus operationalStatus;

private Double latitude;

private Double longitude;

private String hashToken;

private LocalDateTime createdAt;

private LocalDateTime updatedAt=null;

public enum OperationalStatus{
    ACTIVE,
    INACTIVE,
    FAULT
}

}
