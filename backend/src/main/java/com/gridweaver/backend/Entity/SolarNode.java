package com.gridweaver.backend.Entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class SolarNode extends GridNode {

    private Double ratedPower;

    private Double currentPowerOutput;

    private Double temperature;

    private Double totalEnergyGenerated;

    @Enumerated(EnumType.STRING)
    private OperationalStatus operationalStatus;

    @Enumerated(EnumType.STRING)
    private OperationalStatus desiredStatus;

    private Double targetPowerLimit;

    public enum OperationalStatus {
        ACTIVE,
        INACTIVE,
        FAULT
    }
}
