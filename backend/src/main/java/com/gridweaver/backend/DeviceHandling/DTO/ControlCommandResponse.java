package com.gridweaver.backend.DeviceHandling.DTO;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import com.gridweaver.backend.Entity.ControlCommand;
import com.gridweaver.backend.Entity.ControlCommand.CommandStatus;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;

import lombok.Data;

@Data
public class ControlCommandResponse {

    private UUID commandId;
    private UUID deviceId;
    private CommandType commandType;
    private BigDecimal targetPower;
    private CommandStatus commandStatus;
    private String reason;
    private Integer retryCount;
    private UUID sessionId;
    private LocalDateTime createdAt;
    private Instant sentAt;
    private Instant acknowledgedAt;
    private LocalDateTime completedAt;
    private Instant expiresAt;
    private String failureReason;

    public static ControlCommandResponse from(ControlCommand command) {
        ControlCommandResponse response = new ControlCommandResponse();
        response.setCommandId(command.getId());
        response.setDeviceId(command.getGridNode().getId());
        response.setCommandType(command.getCommandType());
        response.setTargetPower(command.getTargetPower());
        response.setCommandStatus(command.getCommandStatus());
        response.setReason(command.getReason());
        response.setRetryCount(command.getRetryCount());
        response.setSessionId(command.getSessionId());
        response.setCreatedAt(command.getCreatedAt());
        response.setSentAt(command.getSentAt());
        response.setAcknowledgedAt(command.getAcknowledgedAt());
        response.setCompletedAt(command.getCompletedAt());
        response.setExpiresAt(command.getExpiresAt());
        response.setFailureReason(command.getFailureReason());
        return response;
    }
}
