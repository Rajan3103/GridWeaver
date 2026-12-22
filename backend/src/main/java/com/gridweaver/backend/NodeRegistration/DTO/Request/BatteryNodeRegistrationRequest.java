package com.gridweaver.backend.NodeRegistration.DTO.Request;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class BatteryNodeRegistrationRequest {

private String deviceIdentifier;

private BigDecimal energyCapacity;

private BigDecimal maxChargingPower;

private BigDecimal maxDischargingPower;

private BigDecimal minChargingPower;

private BigDecimal maxChargeThreshold;

private BigDecimal minChargeThreshold;

private BigDecimal chargingEfficiency;

private Double latitude;

private Double longitude;

}
