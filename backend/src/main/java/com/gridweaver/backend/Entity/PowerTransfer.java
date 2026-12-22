package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.function.BiConsumer;

import jakarta.persistence.Entity;

@Entity
//maintains information about electricity transferred b/w zones
public class PowerTransfer {
private UUID id;

private GridConnection gridConnection;

private GridZone sourceZone;

private GridZone destinationZone;

private BigDecimal requestedPower;

private BigDecimal transferredPower;

private BigDecimal totalTransferredPower;

private TransferStatus status;

private LocalDateTime startedAt;

private enum TransferStatus{
    PENDING,
    ACTIVE,
    COMPLETED,
    FAILED,
    CANCELLED
}
}
