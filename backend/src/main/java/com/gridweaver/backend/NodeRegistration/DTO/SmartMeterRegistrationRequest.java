package com.gridweaver.backend.NodeRegistration.DTO;
import java.math.BigDecimal;

import com.gridweaver.backend.Entity.SmartMeter.ConsumerType;
import lombok.Data;

@Data
public class SmartMeterRegistrationRequest {

private String deviceIdentifier;

private ConsumerType consumerType;

private Double maxLoad;

private Double voltage;

private Double current;

private Double powerFactor;

private Double frequency;

private Double latitude;

private Double longitude;

}
