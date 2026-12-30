package com.gridweaver.backend.Entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class SmartMeter extends GridNode {

    // categorizes consumer demand
    @Enumerated(EnumType.STRING)
    private ConsumerType consumerType;

    // max configured consumer load
    private Double maxLoad;

    // current consumer demand
    private Double currentPowerConsumption;

    // total energy consumed
    private Double totalEnergyConsumed;

    private Double voltage;

    private Double current;

    // represents active-to-apparent power ratio
    private Double powerFactor;

    // monitors grid frequency
    private Double frequency;

    private Double loadLimitKw;

    @Enumerated(EnumType.STRING)
    private LoadControlState loadControlState;

    public enum ConsumerType {
        RESIDENTIAL,
        COMMERCIAL,
        INDUSTRIAL
    }

    public enum LoadControlState {
        NORMAL,
        LIMITED,
        SHED
    }
}
