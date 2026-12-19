package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;

@Entity
//represents a simulated electrical transmission connection b/w two geographical zones
public class GridConnection {
private UUID id;

private GridZone sourceZone;

private GridZone destinationZone;

private BigDecimal maxTransferPower;

private BigDecimal transmissionLossPercentage;

private boolean bidirectional;

private GridConnectionStatus status;

private LocalDateTime createdAt;

private enum GridConnectionStatus{
    ACTIVE,
    INACTIVE,
    FAULT
}
}
