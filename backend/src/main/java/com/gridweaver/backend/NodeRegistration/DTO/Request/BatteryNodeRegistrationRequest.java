package com.gridweaver.backend.NodeRegistration.DTO.Request;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class BatteryNodeRegistrationRequest {

private String deviceIdentifier;

private Double energyCapacity;

private Double maxChargingPower;

private Double maxDischargingPower;

private Double minChargingPower;

private Double maxChargeThreshold;

private Double minChargeThreshold;

private Double chargingEfficiency;

private Double latitude;

private Double longitude;

}
