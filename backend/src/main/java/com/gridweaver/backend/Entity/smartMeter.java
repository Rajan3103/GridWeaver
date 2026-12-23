package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import com.gridweaver.backend.Entity.GridNode.ConnectionStatus;
import jakarta.persistence.Entity;
import lombok.Data;

@Entity
@Data
public class SmartMeter extends GridNode {

    private UUID id;

    //categorizes consumer demand
    private ConsumerType consumerType;

    //max configured consumer load
    private Double maxLoad;

    //current consumer demand
    private Double currentPowerConsumption;

    //total energy consumed
    private Double totalEnergyConsumed;

    private Double voltage;

    private Double current;

    //represents active-to-apparent power ratio
    private Double powerFactor;

    //monitors grid frequency
    private Double frequency;

    private Double latitude;

    private Double longitude;

    private String hashToken;

    private ConnectionStatus connectionStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime lastSeen;

    public enum ConsumerType{
      RESIDENTIAL,
      COMMERCIAL,
      INDUSTRIAL
    }

}
