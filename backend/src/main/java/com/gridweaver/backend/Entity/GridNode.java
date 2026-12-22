package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;

@Entity
public class GridNode {
private UUID id;

private String deviceIdentifier;

private NodeType nodeType;

private BigDecimal latitude;

private BigDecimal longitude;

private GridZone gridZone;

private ConnectionStatus connectionStatus;

private boolean enabled;

private Instant lastSeenAt;

private LocalDateTime createdAt;

private LocalDateTime updatedAt;

private String hashToken;

private enum NodeType{
    SOLAR,
    BATTERY,
    SMART_METER
}

private enum ConnectionStatus{
    ONLINE,
    OFFLINE
}
}
