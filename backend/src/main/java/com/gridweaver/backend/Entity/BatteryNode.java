package com.gridweaver.backend.Entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class BatteryNode extends GridNode {

    // max energy battery can store
    private Double energyCapacity;

    // max rate of absorbing electricity
    private Double maxChargingPower;

    // max rate of supplying electricity
    private Double maxDischargingPower;

    // min energy should remain in battery
    private Double minChargeThreshold;

    // threshold of a battery up to which it should charge
    private Double maxChargeThreshold;

    // accounts for charging loss
    private Double chargingEfficiency;

    private Double storedEnergy;

    // measures power absorbed from grid
    private Double currentChargingPower;

    // measures power supplied to the grid
    private Double currentDischargingPower;

    private Double totalEnergyCharged;

    private Double totalEnergyDischarged;

    private Double temperature;

    @Enumerated(EnumType.STRING)
    private BatteryState currentState;

    @Enumerated(EnumType.STRING)
    private BatteryState desiredState;

    public enum BatteryState {
        IDLE,
        CHARGING,
        DISCHARGING,
        FAULT
    }
}
