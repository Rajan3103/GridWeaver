package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;

import jakarta.persistence.Entity;
import lombok.Data;
@Data
@Entity
public class  BatteryNode extends GridNode  {
private UUID id;

private String deviceIdentifier;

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

private BatteryState currrentState;

private BatteryState desiredState;

// optimistic locking for database updates
private Double version;

private Double latitude;

private Double longitude;

private String hashToken;

private LocalDateTime createdAt;

private LocalDateTime updatedAt;

public enum BatteryState{
    IDLE,
    CHARGING,
    DISCHARGING,
    FAULT
}

}
