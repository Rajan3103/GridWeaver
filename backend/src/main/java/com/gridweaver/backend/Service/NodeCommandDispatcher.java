package com.gridweaver.backend.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.gridweaver.backend.DeviceHandling.DTO.CommandAck;
import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.DeviceHandling.DeviceSession;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand;
import com.gridweaver.backend.Entity.ControlCommand.CommandStatus;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Entity.GridNode;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Exceptions.UnAuthenticatedDeviceException;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.enums.TransitionOutcome;

import tools.jackson.databind.ObjectMapper;

@Service
public class NodeCommandDispatcher {

    public record ActiveCommandSnapshot(
            UUID commandId,
            UUID deviceId,
            DeviceType deviceType,
            CommandType commandType,
            BigDecimal targetPower,
            String expectedState,
            CommandStatus status) {
    }

    private static final double POWER_TOLERANCE_KW = 0.001;

    private final ConnectionRegistry connectionRegistry;
    private final ControlCommandPersistenceService persistenceService;
    private final ObjectMapper objectMapper;
    private final long ackTimeoutMs;
    private final long executionTimeoutMs;
    private final int maxRetries;

    private final ConcurrentHashMap<UUID, PendingCommand> pendingByCommandId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> activeCommandByDeviceId = new ConcurrentHashMap<>();

    public NodeCommandDispatcher(
            ConnectionRegistry connectionRegistry,
            ControlCommandPersistenceService persistenceService,
            ObjectMapper objectMapper) {
        this(connectionRegistry, persistenceService, objectMapper, 5000L, 10000L, 2);
    }

    @Autowired
    public NodeCommandDispatcher(
            ConnectionRegistry connectionRegistry,
            ControlCommandPersistenceService persistenceService,
            ObjectMapper objectMapper,
            @Value("${gridweaver.commands.ack-timeout-ms:5000}") long ackTimeoutMs,
            @Value("${gridweaver.commands.execution-timeout-ms:10000}") long executionTimeoutMs,
            @Value("${gridweaver.commands.max-retries:2}") int maxRetries) {
        this.connectionRegistry = connectionRegistry;
        this.persistenceService = persistenceService;
        this.objectMapper = objectMapper;
        this.ackTimeoutMs = ackTimeoutMs;
        this.executionTimeoutMs = executionTimeoutMs;
        this.maxRetries = maxRetries;
    }

    public ControlCommandResponse dispatch(
            GridNode node,
            DeviceType deviceType,
            CommandType commandType,
            BigDecimal targetPower,
            String expectedState,
            String reason) {
        UUID deviceId = node.getId();
        DeviceSession session = connectionRegistry.getSessionByDeviceId(deviceId)
                .filter(DeviceSession::isAuthenticated)
                .orElseThrow(() -> new IllegalStateException("Device is offline or unauthenticated: " + deviceId));

        if (activeCommandByDeviceId.containsKey(deviceId)) {
            throw new IllegalStateException("Device already has an active command in flight: " + deviceId);
        }

        Instant initialExpiresAt = Instant.now().plusMillis(ackTimeoutMs + executionTimeoutMs);
        ControlCommand command = persistenceService.createPendingCommand(
                node,
                commandType,
                targetPower,
                reason,
                session.getSessionId(),
                initialExpiresAt);
        UUID commandId = command.getId();

        UUID existing = activeCommandByDeviceId.putIfAbsent(deviceId, commandId);
        if (existing != null) {
            persistenceService.markFailed(commandId, "Superseded by concurrent active command");
            throw new IllegalStateException("Device already has an active command in flight: " + deviceId);
        }

        PendingCommand pending = new PendingCommand(
                commandId,
                deviceId,
                deviceType,
                commandType,
                targetPower,
                expectedState,
                initialExpiresAt);
        pendingByCommandId.put(commandId, pending);

        boolean sent = sendOverSession(session, pending);
        if (!sent) {
            removePending(pending);
            connectionRegistry.unregisterSession(session);
            session.close();
            persistenceService.markFailed(commandId, "Failed to send command over socket");
            throw new IllegalStateException("Failed to deliver command to device: " + deviceId);
        }

        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(ackTimeoutMs + executionTimeoutMs);
        boolean transitionedToSent = false;
        pending.lock.lock();
        try {
            if (pending.status == CommandStatus.PENDING) {
                pending.status = CommandStatus.SENT;
                pending.sentAt = now;
                pending.ackDeadline = now.plusMillis(ackTimeoutMs);
                pending.expiresAt = expiresAt;
                transitionedToSent = true;
            }
        } finally {
            pending.lock.unlock();
        }

        if (transitionedToSent) {
            persistenceService.markSent(commandId, now, expiresAt);
        }

        return persistenceService.getCommand(commandId);
    }

    public boolean hasActiveCommand(UUID deviceId) {
        return activeCommandByDeviceId.containsKey(deviceId);
    }

    public Optional<ActiveCommandSnapshot> getActiveCommand(UUID deviceId) {
        UUID commandId = activeCommandByDeviceId.get(deviceId);
        if (commandId == null) {
            return Optional.empty();
        }
        PendingCommand pending = pendingByCommandId.get(commandId);
        if (pending == null) {
            return Optional.empty();
        }
        pending.lock.lock();
        try {
            if (pending.completed) {
                return Optional.empty();
            }
            return Optional.of(new ActiveCommandSnapshot(
                    pending.commandId,
                    pending.deviceId,
                    pending.deviceType,
                    pending.commandType,
                    pending.targetPower,
                    pending.expectedState,
                    pending.status));
        } finally {
            pending.lock.unlock();
        }
    }

    public boolean cancelActiveCommand(UUID deviceId, String reason) {
        UUID commandId = activeCommandByDeviceId.get(deviceId);
        if (commandId == null) {
            return false;
        }
        PendingCommand pending = pendingByCommandId.get(commandId);
        if (pending != null && completePendingIfActive(pending)) {
            persistenceService.markCancelled(pending.commandId, reason);
            return true;
        }
        return false;
    }

    public void handleCommandAck(CommandAck ack, DeviceSession session) {
        if (ack == null || ack.getCommandId() == null) {
            throw new IllegalArgumentException("commandId is required in COMMAND_ACK");
        }
        if (ack.getDeviceId() != null && !ack.getDeviceId().equals(session.getDeviceId())) {
            throw new UnAuthenticatedDeviceException("COMMAND_ACK deviceId does not match authenticated session");
        }

        PendingCommand pending = pendingByCommandId.get(ack.getCommandId());
        if (pending == null) {
            return;
        }

        String normalizedStatus = ack.getStatus() != null
                ? ack.getStatus().trim().toUpperCase()
                : "";
        boolean explicitExecuted = "EXECUTED".equals(normalizedStatus) && !Boolean.FALSE.equals(ack.getAccepted());
        boolean explicitCancelled = "CANCELLED".equals(normalizedStatus);

        Instant now = Instant.now();
        Instant executionDeadline = now.plusMillis(executionTimeoutMs);
        boolean markFailed = false;
        boolean markCancelled = false;
        boolean markExecuted = false;
        boolean markAcknowledged = false;
        String failureReason = null;

        pending.lock.lock();
        try {
            if (!pending.deviceId.equals(session.getDeviceId())) {
                throw new UnAuthenticatedDeviceException("COMMAND_ACK command does not belong to authenticated session");
            }
            if (pending.completed) {
                return;
            }
            if (explicitCancelled) {
                pending.completed = true;
                markCancelled = true;
                failureReason = defaultReason(ack.getReason(), "Command cancelled by device");
            } else if (!ack.isAccepted()) {
                pending.completed = true;
                markFailed = true;
                failureReason = defaultReason(ack.getReason(), "Command rejected by device");
            } else if (explicitExecuted) {
                pending.completed = true;
                pending.status = CommandStatus.EXECUTED;
                markExecuted = true;
            } else if (pending.status == CommandStatus.PENDING || pending.status == CommandStatus.SENT) {
                pending.status = CommandStatus.ACKNOWLEDGED;
                pending.executionDeadline = executionDeadline;
                pending.expiresAt = executionDeadline;
                markAcknowledged = true;
            }
        } finally {
            pending.lock.unlock();
        }

        if (markCancelled) {
            removePending(pending);
            persistenceService.markCancelled(pending.commandId, failureReason);
        } else if (markFailed) {
            removePending(pending);
            persistenceService.markFailed(pending.commandId, failureReason);
        } else if (markExecuted) {
            removePending(pending);
            persistenceService.markAcknowledged(pending.commandId, now, executionDeadline);
            persistenceService.markExecuted(pending.commandId, LocalDateTime.now());
        } else if (markAcknowledged) {
            persistenceService.markAcknowledged(pending.commandId, now, executionDeadline);
        }
    }

    public void reconcileBatteryTelemetry(BatteryNode batteryNode, BatteryState previousState) {
        reconcileBatteryTelemetry(batteryNode, previousState, null);
    }

    public void reconcileBatteryTelemetry(
            BatteryNode batteryNode,
            BatteryState previousState,
            BatteryEvent triggerEvent) {
        UUID commandId = activeCommandByDeviceId.get(batteryNode.getId());
        UUID executedCommandId = null;

        if (commandId != null) {
            PendingCommand pending = pendingByCommandId.get(commandId);
            if (pending != null && pending.deviceType == DeviceType.BATTERY_NODE) {
                BatteryState reported = batteryNode.getCurrentState();
                if (reported != null && reported.name().equals(pending.expectedState)
                        && completePendingIfActive(pending)) {
                    executedCommandId = pending.commandId;
                    persistenceService.markExecuted(executedCommandId, LocalDateTime.now());
                }
            }
        }

        BatteryState current = batteryNode.getCurrentState();
        if (current != null && previousState != current) {
            TransitionOutcome outcome = current == BatteryState.FAULT
                    ? TransitionOutcome.FAULT
                    : (previousState == BatteryState.FAULT && current == BatteryState.IDLE
                            ? TransitionOutcome.RECOVERY
                            : TransitionOutcome.CONFIRMED);
            String reason = executedCommandId != null
                    ? "Command execution confirmed by telemetry"
                    : "Telemetry state change";
            persistenceService.recordBatteryStateTransition(
                    batteryNode.getId(),
                    previousState,
                    current,
                    triggerEvent,
                    outcome,
                    reason,
                    executedCommandId,
                    Instant.now());
        }
    }

    public void reconcileSolarTelemetry(SolarNode solarNode) {
        UUID commandId = activeCommandByDeviceId.get(solarNode.getId());
        if (commandId == null) {
            return;
        }
        PendingCommand pending = pendingByCommandId.get(commandId);
        if (pending == null || pending.deviceType != DeviceType.SOLAR_NODE) {
            return;
        }

        boolean statusMatches = solarNode.getOperationalStatus() != null
                && solarNode.getOperationalStatus().name().equals(pending.expectedState);
        if (!statusMatches) {
            return;
        }

        if (pending.commandType == CommandType.CURTAIL_GENERATION || pending.commandType == CommandType.STOP) {
            Double power = solarNode.getCurrentPowerOutput();
            if (power != null && pending.targetPower != null
                    && power > pending.targetPower.doubleValue() + POWER_TOLERANCE_KW) {
                return;
            }
        }

        if (completePendingIfActive(pending)) {
            persistenceService.markExecuted(pending.commandId, LocalDateTime.now());
        }
    }

    public void reconcileSmartMeterTelemetry(SmartMeter smartMeter) {
        UUID commandId = activeCommandByDeviceId.get(smartMeter.getId());
        if (commandId == null) {
            return;
        }
        PendingCommand pending = pendingByCommandId.get(commandId);
        if (pending == null || pending.deviceType != DeviceType.SMART_METER) {
            return;
        }

        Double consumption = smartMeter.getCurrentPowerConsumption();
        boolean matched;
        if (pending.commandType == CommandType.RESTORE_LOAD) {
            matched = pending.status == CommandStatus.ACKNOWLEDGED
                    && (consumption == null || pending.targetPower == null
                            || consumption <= pending.targetPower.doubleValue() + POWER_TOLERANCE_KW);
        } else {
            matched = consumption != null && pending.targetPower != null
                    && consumption <= pending.targetPower.doubleValue() + POWER_TOLERANCE_KW;
        }

        if (matched && completePendingIfActive(pending)) {
            persistenceService.markExecuted(pending.commandId, LocalDateTime.now());
        }
    }

    public void handleDeviceDisconnect(UUID deviceId) {
        UUID commandId = activeCommandByDeviceId.get(deviceId);
        if (commandId == null) {
            return;
        }
        PendingCommand pending = pendingByCommandId.get(commandId);
        if (pending != null && completePendingIfActive(pending)) {
            persistenceService.markFailed(pending.commandId, "Device disconnected before command completed");
        }
    }

    @Scheduled(fixedDelayString = "${gridweaver.commands.sweep-interval-ms:1000}")
    public void sweepExpiredCommands() {
        if (pendingByCommandId.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        for (PendingCommand pending : List.copyOf(pendingByCommandId.values())) {
            boolean shouldRetry = false;
            boolean shouldTimeoutAck = false;
            boolean shouldFailExec = false;
            int newRetryCount = 0;

            pending.lock.lock();
            try {
                if (pending.completed) {
                    continue;
                }
                if (pending.status == CommandStatus.SENT && pending.ackDeadline != null && now.isAfter(pending.ackDeadline)) {
                    if (pending.retryCount < maxRetries) {
                        pending.retryCount += 1;
                        newRetryCount = pending.retryCount;
                        pending.sentAt = now;
                        pending.ackDeadline = now.plusMillis(ackTimeoutMs);
                        pending.expiresAt = now.plusMillis(ackTimeoutMs + executionTimeoutMs);
                        shouldRetry = true;
                    } else {
                        pending.completed = true;
                        shouldTimeoutAck = true;
                    }
                } else if (pending.status == CommandStatus.ACKNOWLEDGED
                        && pending.executionDeadline != null
                        && now.isAfter(pending.executionDeadline)) {
                    pending.completed = true;
                    shouldFailExec = true;
                }
            } finally {
                pending.lock.unlock();
            }

            if (shouldRetry) {
                DeviceSession session = connectionRegistry.getSessionByDeviceId(pending.deviceId)
                        .filter(DeviceSession::isAuthenticated)
                        .orElse(null);
                if (session != null && sendOverSession(session, pending)) {
                    persistenceService.updateRetryCount(
                            pending.commandId,
                            newRetryCount,
                            now,
                            now.plusMillis(ackTimeoutMs + executionTimeoutMs));
                } else if (completePendingIfActive(pending)) {
                    persistenceService.markTimedOut(
                            pending.commandId,
                            "Device offline during command retry");
                }
            } else if (shouldTimeoutAck) {
                removePending(pending);
                persistenceService.markTimedOut(pending.commandId, "Timed out waiting for COMMAND_ACK");
            } else if (shouldFailExec) {
                removePending(pending);
                persistenceService.markFailed(
                        pending.commandId,
                        "Device acknowledged command but telemetry did not confirm execution in time");
            }
        }
    }

    public int getPendingCommandCount() {
        return pendingByCommandId.size();
    }

    public void clearRuntimeTracking() {
        pendingByCommandId.clear();
        activeCommandByDeviceId.clear();
    }

    private boolean completePendingIfActive(PendingCommand pending) {
        pending.lock.lock();
        try {
            if (pending.completed) {
                return false;
            }
            pending.completed = true;
        } finally {
            pending.lock.unlock();
        }
        removePending(pending);
        return true;
    }

    private void removePending(PendingCommand pending) {
        pendingByCommandId.remove(pending.commandId, pending);
        activeCommandByDeviceId.remove(pending.deviceId, pending.commandId);
    }

    private boolean sendOverSession(DeviceSession session, PendingCommand pending) {
        try {
            Map<String, Object> frame = new LinkedHashMap<>();
            frame.put("messageType", "COMMAND");
            frame.put("commandId", pending.commandId.toString());
            frame.put("deviceId", pending.deviceId.toString());
            frame.put("deviceType", pending.deviceType.name());
            frame.put("commandType", pending.commandType.name());
            if (pending.targetPower != null) {
                frame.put("targetPower", pending.targetPower);
                frame.put("payload", Map.of("targetPower", pending.targetPower));
            }
            if (pending.expectedState != null) {
                frame.put("requestedState", pending.expectedState);
            }
            frame.put("issuedAt", Instant.now().toString());
            String json = objectMapper.writeValueAsString(frame);
            return session.sendMessage(json);
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    private static String defaultReason(String reason, String fallback) {
        return (reason == null || reason.isBlank()) ? fallback : reason;
    }

    private static final class PendingCommand {
        private final UUID commandId;
        private final UUID deviceId;
        private final DeviceType deviceType;
        private final CommandType commandType;
        private final BigDecimal targetPower;
        private final String expectedState;
        private final ReentrantLock lock = new ReentrantLock();

        private CommandStatus status = CommandStatus.PENDING;
        private int retryCount = 0;
        private Instant sentAt;
        private Instant ackDeadline;
        private Instant executionDeadline;
        private Instant expiresAt;
        private boolean completed = false;

        private PendingCommand(
                UUID commandId,
                UUID deviceId,
                DeviceType deviceType,
                CommandType commandType,
                BigDecimal targetPower,
                String expectedState,
                Instant expiresAt) {
            this.commandId = commandId;
            this.deviceId = deviceId;
            this.deviceType = deviceType;
            this.commandType = commandType;
            this.targetPower = targetPower;
            this.expectedState = expectedState;
            this.expiresAt = expiresAt;
        }
    }
}
