package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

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
public class ControlCommand {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Setter(AccessLevel.NONE)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grid_node_id", nullable = false)
    private GridNode gridNode;

    @Enumerated(EnumType.STRING)
    private CommandType commandType;

    private BigDecimal targetPower;

    @Enumerated(EnumType.STRING)
    private CommandStatus commandStatus;

    private String reason;

    private Integer retryCount;

    @CreationTimestamp
    @Setter(AccessLevel.NONE)
    private LocalDateTime createdAt;

    private Instant sentAt;

    private Instant acknowledgedAt;

    private LocalDateTime completedAt;

    private Instant expiresAt;

    private UUID sessionId;

    private String failureReason;

    public enum CommandType {
        CHARGE,
        DISCHARGE,
        STOP,
        CURTAIL_GENERATION,
        RESUME_GENERATION,
        LIMIT_LOAD,
        SHED_LOAD,
        RESTORE_LOAD
    }

    public enum CommandStatus {
        PENDING,
        SENT,
        ACKNOWLEDGED,
        EXECUTED,
        FAILED,
        TIMED_OUT,
        CANCELLED
    }
}
