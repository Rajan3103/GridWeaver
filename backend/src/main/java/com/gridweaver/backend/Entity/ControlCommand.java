package com.gridweaver.backend.Entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;

@Entity
public class ControlCommand {
private UUID id;

private GridNode gridNode;

private CommandType commandType;

private BigDecimal targetPower;

private CommandStatus commandStatus;

private String reason;

private Integer retryCount;

private LocalDateTime createdAt;

private Instant sentAt;

private Instant acknowledgedAt;

private LocalDateTime completedAt;

private String failureReason;

private enum CommandType{
    CHARGE,
    DISCHARGE,
    STOP,
    CURTAIL_GENERATION
}

private enum CommandStatus{
    PENDING,
    SENT,
    ACKNOWLEDGED,
    EXECUTED,
    FAILED,
    TIMED_OUT
}
}
