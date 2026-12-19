package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public class smartMeter {

    private UUID id;

    //categorizes consumer demand
    private ConsumerType consumerType;

    //max configured consumer load
    private BigDecimal maxLoad;

    //current consumer demand
    private BigDecimal currentPowrConsumption;

    //total energy consumed
    private BigDecimal totalEnergyConsumed;

    private BigDecimal voltage;

    private BigDecimal current;

    //represents active-to-apparent power ratio
    private BigDecimal powerFactor;

    //monitors grid frequency
    private BigDecimal frequency;

    private BigDecimal latitude;

    private BigDecimal longitude;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public enum ConsumerType{
      RESIDENTIAL,
      COMMERCIAL,
      INDUSTRIAL
    }
}
