package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;

@Entity
public class BatteryNode {
private UUID id;

//max energy battery can store
private BigDecimal energyCapacity;

//max rate of absorbing electricity
private BigDecimal maxChargingPower;

//max rate of supplying electricity
private BigDecimal maxDischargingPower;

//min energy should remain in battery
private BigDecimal minChargeThreshold;

//threshold of a battery upto which it should charge
private BigDecimal maxChargeThreshold;

//accounts for charging losss
private BigDecimal chargingEfficiency;

private BigDecimal storedEnergy;

//measures power absorbed from grid
private BigDecimal currentChargingPower;

//measures power supplied to the grid
private BigDecimal currentDischargingPower;

private BigDecimal totalEnergyCharged;

private BigDecimal totalEnergyDischarged;

private BigDecimal temperature;

private BatteryState desiredState;

// optimistic locking for database updates
private BigDecimal version;

private BigDecimal latitude;

private BigDecimal longitude;

private LocalDateTime createdAt;

private LocalDateTime updatedAt=null;

public enum BatteryState{
    IDLE,
    CHARGING,
    DISCHARGING,
    FAULT
}

}
