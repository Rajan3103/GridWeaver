package com.gridweaver.backend.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand;
import com.gridweaver.backend.Entity.ControlCommand.CommandStatus;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Entity.GridNode;
import com.gridweaver.backend.Entity.StateTransitionLog;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.ControlCommandRepository;
import com.gridweaver.backend.Repository.GridNodeRepository;
import com.gridweaver.backend.Repository.StateTransitionLogRepository;

@Service
public class ControlCommandPersistenceService {

    private final ControlCommandRepository controlCommandRepository;
    private final GridNodeRepository gridNodeRepository;
    private final BatteryNodeRepository batteryNodeRepository;
    private final StateTransitionLogRepository stateTransitionLogRepository;

    public ControlCommandPersistenceService(
            ControlCommandRepository controlCommandRepository,
            GridNodeRepository gridNodeRepository,
            BatteryNodeRepository batteryNodeRepository,
            StateTransitionLogRepository stateTransitionLogRepository) {
        this.controlCommandRepository = controlCommandRepository;
        this.gridNodeRepository = gridNodeRepository;
        this.batteryNodeRepository = batteryNodeRepository;
        this.stateTransitionLogRepository = stateTransitionLogRepository;
    }

    @Transactional
    public ControlCommand createPendingCommand(
            GridNode node,
            CommandType commandType,
            BigDecimal targetPower,
            String reason,
            UUID sessionId) {
        gridNodeRepository.save(node);

        ControlCommand command = new ControlCommand();
        command.setGridNode(node);
        command.setCommandType(commandType);
        command.setTargetPower(targetPower);
        command.setCommandStatus(CommandStatus.PENDING);
        command.setReason(reason);
        command.setRetryCount(0);
        command.setSessionId(sessionId);

        return controlCommandRepository.save(command);
    }

    @Transactional
    public void markSent(UUID commandId, Instant sentAt) {
        controlCommandRepository.findById(commandId).ifPresent(command -> {
            if (command.getCommandStatus() == CommandStatus.PENDING) {
                command.setCommandStatus(CommandStatus.SENT);
                command.setSentAt(sentAt);
                controlCommandRepository.save(command);
            }
        });
    }

    @Transactional
    public void updateRetryCount(UUID commandId, int retryCount, Instant sentAt) {
        controlCommandRepository.findById(commandId).ifPresent(command -> {
            if (command.getCommandStatus() == CommandStatus.SENT
                    || command.getCommandStatus() == CommandStatus.PENDING) {
                command.setCommandStatus(CommandStatus.SENT);
                command.setRetryCount(retryCount);
                command.setSentAt(sentAt);
                controlCommandRepository.save(command);
            }
        });
    }

    @Transactional
    public void markAcknowledged(UUID commandId, Instant acknowledgedAt) {
        controlCommandRepository.findById(commandId).ifPresent(command -> {
            if (command.getCommandStatus() == CommandStatus.PENDING
                    || command.getCommandStatus() == CommandStatus.SENT) {
                command.setCommandStatus(CommandStatus.ACKNOWLEDGED);
                command.setAcknowledgedAt(acknowledgedAt);
                controlCommandRepository.save(command);
            }
        });
    }

    @Transactional
    public void markExecuted(UUID commandId, LocalDateTime completedAt) {
        controlCommandRepository.findById(commandId).ifPresent(command -> {
            CommandStatus status = command.getCommandStatus();
            if (status == CommandStatus.PENDING
                    || status == CommandStatus.SENT
                    || status == CommandStatus.ACKNOWLEDGED) {
                command.setCommandStatus(CommandStatus.EXECUTED);
                command.setCompletedAt(completedAt);
                controlCommandRepository.save(command);
            }
        });
    }

    @Transactional
    public void markFailed(UUID commandId, String failureReason) {
        controlCommandRepository.findById(commandId).ifPresent(command -> {
            if (!isTerminal(command.getCommandStatus())) {
                command.setCommandStatus(CommandStatus.FAILED);
                command.setFailureReason(failureReason);
                command.setCompletedAt(LocalDateTime.now());
                controlCommandRepository.save(command);
            }
        });
    }

    @Transactional
    public void markTimedOut(UUID commandId, String failureReason) {
        controlCommandRepository.findById(commandId).ifPresent(command -> {
            if (!isTerminal(command.getCommandStatus())) {
                command.setCommandStatus(CommandStatus.TIMED_OUT);
                command.setFailureReason(failureReason);
                command.setCompletedAt(LocalDateTime.now());
                controlCommandRepository.save(command);
            }
        });
    }

    @Transactional
    public void recordBatteryStateTransition(
            UUID batteryNodeId,
            BatteryState previousState,
            BatteryState newState,
            String reason,
            UUID controlCommandId,
            Instant timestamp) {
        BatteryNode batteryNode = batteryNodeRepository.findById(batteryNodeId).orElse(null);
        if (batteryNode == null) {
            return;
        }
        StateTransitionLog log = new StateTransitionLog();
        log.setBatteryNode(batteryNode);
        log.setBatteryState(previousState);
        log.setNewState(newState);
        log.setReason(reason);
        if (controlCommandId != null) {
            controlCommandRepository.findById(controlCommandId).ifPresent(log::setControlCommand);
        }
        log.setTimestamp(timestamp);
        stateTransitionLogRepository.save(log);
    }

    @Transactional(readOnly = true)
    public ControlCommandResponse getCommand(UUID commandId) {
        ControlCommand command = controlCommandRepository.findById(commandId)
                .orElseThrow(() -> new DeviceNotFountException("ControlCommand not found: " + commandId));
        return ControlCommandResponse.from(command);
    }

    @Transactional(readOnly = true)
    public List<ControlCommandResponse> getCommandsForDevice(UUID deviceId) {
        return controlCommandRepository.findByGridNode_IdOrderByCreatedAtDesc(deviceId).stream()
                .map(ControlCommandResponse::from)
                .toList();
    }

    private static boolean isTerminal(CommandStatus status) {
        return status == CommandStatus.EXECUTED
                || status == CommandStatus.FAILED
                || status == CommandStatus.TIMED_OUT;
    }
}
