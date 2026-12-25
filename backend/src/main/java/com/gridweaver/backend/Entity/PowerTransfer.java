package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
// maintains information about electricity transferred b/w zones
public class PowerTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Setter(AccessLevel.NONE)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grid_connection_id", nullable = false)
    private GridConnection gridConnection;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_zone_id", nullable = false)
    private GridZone sourceZone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_zone_id", nullable = false)
    private GridZone destinationZone;

    private BigDecimal requestedPower;

    private BigDecimal transferredPower;

    private BigDecimal totalTransferredPower;

    @Enumerated(EnumType.STRING)
    private TransferStatus status;

    private LocalDateTime startedAt;

    public enum TransferStatus {
        PENDING,
        ACTIVE,
        COMPLETED,
        FAILED,
        CANCELLED
    }
}
