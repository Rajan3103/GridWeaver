package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import com.gridweaver.backend.Entity.GridNode.ConnectionStatus;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;

import jakarta.persistence.Entity;
import lombok.Data;
@Data
@Entity
public class  BatteryNode extends GridNode  {
private UUID id;

private String deviceIdentifier;

//max energy battery can store
private Double energyCapacity;

//max rate of absorbing electricity
private Double maxChargingPower;

//max rate of supplying electricity
private Double maxDischargingPower;

//min energy should remain in battery
private Double minChargeThreshold;

//threshold of a battery upto which it should charge
private Double maxChargeThreshold;

//accounts for charging losss
private Double chargingEfficiency;

private Double storedEnergy;

//measures power absorbed from grid
private Double currentChargingPower;

//measures power supplied to the grid
private Double currentDischargingPower;

private Double totalEnergyCharged;

private Double totalEnergyDischarged;

private Double temperature;

private BatteryState currrentState;

private BatteryState desiredState;

// optimistic locking for database updates
private Double version;

private Double latitude;

private Double longitude;

private String hashToken;

private LocalDateTime createdAt;

private LocalDateTime updatedAt;

private ConnectionStatus connectionStatus;

private LocalDateTime lastSeen;

public enum BatteryState{
    IDLE,
    CHARGING,
    DISCHARGING,
    FAULT
}

}
