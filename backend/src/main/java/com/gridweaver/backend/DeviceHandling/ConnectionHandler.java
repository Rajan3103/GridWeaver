package com.gridweaver.backend.DeviceHandling;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.gridweaver.backend.DeviceHandling.DTO.BatteryTelemetry;
import com.gridweaver.backend.DeviceHandling.DTO.CommandAck;
import com.gridweaver.backend.DeviceHandling.DTO.DeviceAuthenticationRequest;
import com.gridweaver.backend.DeviceHandling.DTO.HeartBeat;
import com.gridweaver.backend.DeviceHandling.DTO.SmartMeterTelemetry;
import com.gridweaver.backend.DeviceHandling.DTO.SolarTelemetry;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.GridNode;
import com.gridweaver.backend.Entity.GridNode.ConnectionStatus;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.Exceptions.UnAuthenticatedDeviceException;
import com.gridweaver.backend.Exceptions.UndefinedMessageTypeException;
import com.gridweaver.backend.Exceptions.UnknownDeviceException;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.GridNodeRepository;
import com.gridweaver.backend.Repository.SmartMeterRepository;
import com.gridweaver.backend.Repository.SolarNodeRepository;
import com.gridweaver.backend.Service.ConnectionRegistry;
import com.gridweaver.backend.Service.DeviceCredentialService;
import com.gridweaver.backend.Service.NodeCommandDispatcher;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class ConnectionHandler {

    private static final int READER_BUFFER_CHARS = 2048;
    private static final int WRITER_BUFFER_CHARS = 1024;

    private final ObjectMapper objectMapper;
    private final GridNodeRepository gridNodeRepository;
    private final BatteryNodeRepository batteryNodeRepository;
    private final SolarNodeRepository solarNodeRepository;
    private final SmartMeterRepository smartMeterRepository;
    private final DeviceCredentialService deviceCredentialService;
    private final ConnectionRegistry connectionRegistry;
    private final NodeCommandDispatcher nodeCommandDispatcher;
    private final int authTimeoutMs;
    private final int idleTimeoutMs;
    private final int maxFrameChars;

    public ConnectionHandler(
            ObjectMapper objectMapper,
            GridNodeRepository gridNodeRepository,
            BatteryNodeRepository batteryNodeRepository,
            SolarNodeRepository solarNodeRepository,
            SmartMeterRepository smartMeterRepository,
            DeviceCredentialService deviceCredentialService,
            ConnectionRegistry connectionRegistry,
            NodeCommandDispatcher nodeCommandDispatcher) {
        this(
                objectMapper,
                gridNodeRepository,
                batteryNodeRepository,
                solarNodeRepository,
                smartMeterRepository,
                deviceCredentialService,
                connectionRegistry,
                nodeCommandDispatcher,
                3000,
                15000,
                16384);
    }

    @Autowired
    public ConnectionHandler(
            ObjectMapper objectMapper,
            GridNodeRepository gridNodeRepository,
            BatteryNodeRepository batteryNodeRepository,
            SolarNodeRepository solarNodeRepository,
            SmartMeterRepository smartMeterRepository,
            DeviceCredentialService deviceCredentialService,
            ConnectionRegistry connectionRegistry,
            NodeCommandDispatcher nodeCommandDispatcher,
            @Value("${gridweaver.socket.auth-timeout-ms:3000}") int authTimeoutMs,
            @Value("${gridweaver.socket.idle-timeout-ms:15000}") int idleTimeoutMs,
            @Value("${gridweaver.socket.max-frame-chars:16384}") int maxFrameChars) {
        this.objectMapper = objectMapper;
        this.gridNodeRepository = gridNodeRepository;
        this.batteryNodeRepository = batteryNodeRepository;
        this.solarNodeRepository = solarNodeRepository;
        this.smartMeterRepository = smartMeterRepository;
        this.deviceCredentialService = deviceCredentialService;
        this.connectionRegistry = connectionRegistry;
        this.nodeCommandDispatcher = nodeCommandDispatcher;
        this.authTimeoutMs = authTimeoutMs;
        this.idleTimeoutMs = idleTimeoutMs;
        this.maxFrameChars = maxFrameChars;
    }

    public void handle(Socket socket) {
        DeviceSession session = null;

        try (socket;
                BufferedReader bufferedReader = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8),
                        READER_BUFFER_CHARS);
                BufferedWriter bufferedWriter = new BufferedWriter(
                        new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8),
                        WRITER_BUFFER_CHARS)) {

            socket.setSoTimeout(authTimeoutMs);
            String message;

            while ((message = readLineBounded(bufferedReader, maxFrameChars)) != null) {
                try {
                    JsonNode json = objectMapper.readTree(message);
                    JsonNode typeNode = json.get("messageType");
                    if (typeNode == null || !typeNode.isString()) {
                        throw new UndefinedMessageTypeException("Missing or invalid messageType");
                    }

                    String messageType = typeNode.asString();
                    if ("AUTHENTICATION".equals(messageType)) {
                        if (session != null && session.isAuthenticated()) {
                            sendFrame(bufferedWriter, Map.of(
                                    "messageType", "ERROR",
                                    "error", "Session is already authenticated"));
                            continue;
                        }
                        session = handleAuthentication(message, socket, bufferedWriter);
                        socket.setSoTimeout(idleTimeoutMs);
                        session.sendMessage(objectMapper.writeValueAsString(Map.of(
                                "messageType", "AUTH_RESULT",
                                "status", "OK",
                                "sessionId", session.getSessionId().toString())));
                    } else if ("TELEMETRY".equals(messageType)) {
                        requireAuthenticated(session);
                        handleTelemetry(json, message, session);
                    } else if ("HEARTBEAT".equals(messageType)) {
                        requireAuthenticated(session);
                        handleHeartBeat(message, session);
                    } else if ("COMMAND_ACK".equals(messageType)) {
                        requireAuthenticated(session);
                        CommandAck ack = objectMapper.readValue(message, CommandAck.class);
                        nodeCommandDispatcher.handleCommandAck(ack, session);
                    } else {
                        throw new UndefinedMessageTypeException("Invalid message type: " + messageType);
                    }
                } catch (DeviceNotFountException | UnAuthenticatedDeviceException | UnknownDeviceException ex) {
                    sendErrorSafely(bufferedWriter, session, ex.getMessage());
                    break;
                } catch (UndefinedMessageTypeException | JacksonException | IllegalArgumentException ex) {
                    sendErrorSafely(bufferedWriter, session, ex.getMessage());
                    if (session == null || !session.isAuthenticated()) {
                        break;
                    }
                }
            }
        } catch (SocketTimeoutException ignored) {
        } catch (IOException ignored) {
        } finally {
            if (session != null) {
                boolean wasActive = connectionRegistry.unregisterSession(session);
                session.close();
                if (wasActive) {
                    nodeCommandDispatcher.handleDeviceDisconnect(session.getDeviceId());
                    markNodeOffline(session);
                }
            }
            connectionRegistry.unregisterRawSocket(socket);
        }
    }

    DeviceSession handleAuthentication(String message, Socket socket, BufferedWriter writer) {
        DeviceAuthenticationRequest request = objectMapper.readValue(message, DeviceAuthenticationRequest.class);
        if (request.getDeviceId() == null || request.getDeviceType() == null || request.getSecretToken() == null) {
            throw new UnAuthenticatedDeviceException("deviceId, deviceType, and secretToken are required");
        }

        UUID deviceId = request.getDeviceId();
        DeviceType deviceType = request.getDeviceType();

        GridNode node = gridNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Device not found: " + deviceId));

        if (!node.isEnabled()) {
            throw new UnAuthenticatedDeviceException("Device is disabled");
        }
        if (node.getNodeType() != deviceType.toNodeType()) {
            throw new UnknownDeviceException("Device type mismatch for device: " + deviceId);
        }
        if (!deviceCredentialService.verifyToken(request.getSecretToken(), node.getHashToken())) {
            throw new UnAuthenticatedDeviceException("Invalid device credentials");
        }

        DeviceSession session = new DeviceSession(
                UUID.randomUUID(),
                node.getId(),
                node.getDeviceIdentifier(),
                deviceType,
                socket,
                writer);

        connectionRegistry.registerAuthenticatedSession(session);

        node.setConnectionStatus(ConnectionStatus.ONLINE);
        node.setLastSeenAt(session.getCreatedAt());
        gridNodeRepository.save(node);

        return session;
    }

    void handleTelemetry(JsonNode json, String rawMessage, DeviceSession session) {
        requireAuthenticated(session);

        JsonNode typeNode = json.get("deviceType");
        String deviceTypeStr = (typeNode != null && typeNode.isString())
                ? typeNode.asString()
                : session.getDeviceType().name();

        if (!session.getDeviceType().name().equals(deviceTypeStr)) {
            throw new UnknownDeviceException("Telemetry deviceType does not match authenticated session");
        }

        if ("BATTERY_NODE".equals(deviceTypeStr)) {
            handleBatteryTelemetry(rawMessage, session);
        } else if ("SOLAR_NODE".equals(deviceTypeStr)) {
            handleSolarTelemetry(rawMessage, session);
        } else if ("SMART_METER".equals(deviceTypeStr)) {
            handleSmartMeterTelemetry(rawMessage, session);
        } else {
            throw new UnknownDeviceException("Unknown device type: " + deviceTypeStr);
        }
    }

    void handleBatteryTelemetry(String message, DeviceSession session) {
        requireAuthenticated(session);
        BatteryTelemetry telemetry = objectMapper.readValue(message, BatteryTelemetry.class);
        UUID deviceId = resolveAndVerifyDeviceId(telemetry.getDeviceId(), session);

        BatteryNode batteryNode = batteryNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Device not found: " + deviceId));

        BatteryState previousState = batteryNode.getCurrentState();
        batteryNode.setStoredEnergy(telemetry.getStoredEnergyKw());
        batteryNode.setCurrentChargingPower(telemetry.getCurrentChargingPower());
        batteryNode.setCurrentDischargingPower(telemetry.getCurrentDischargingPower());
        batteryNode.setTotalEnergyCharged(telemetry.getTotalEnergyCharged());
        batteryNode.setTotalEnergyDischarged(telemetry.getTotalEnergyDischarged());
        batteryNode.setCurrentState(telemetry.getCurrentState());
        batteryNode.setTemperature(telemetry.getTemperature());
        batteryNode.setLastSeenAt(Instant.now());

        BatteryNode saved = batteryNodeRepository.save(batteryNode);
        nodeCommandDispatcher.reconcileBatteryTelemetry(saved, previousState);
    }

    public void handleSolarTelemetry(String message, DeviceSession session) {
        requireAuthenticated(session);
        SolarTelemetry telemetry = objectMapper.readValue(message, SolarTelemetry.class);
        UUID deviceId = resolveAndVerifyDeviceId(telemetry.getDeviceId(), session);

        SolarNode solarNode = solarNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Device not found: " + deviceId));

        solarNode.setCurrentPowerOutput(telemetry.getCurrentPowerOutput());
        solarNode.setTotalEnergyGenerated(telemetry.getTotalEnergyGenerated());
        solarNode.setTemperature(telemetry.getTemperature());
        solarNode.setOperationalStatus(telemetry.getOperationalStatus());
        solarNode.setLastSeenAt(Instant.now());

        SolarNode saved = solarNodeRepository.save(solarNode);
        nodeCommandDispatcher.reconcileSolarTelemetry(saved);
    }

    public void handleSmartMeterTelemetry(String message, DeviceSession session) {
        requireAuthenticated(session);
        SmartMeterTelemetry telemetry = objectMapper.readValue(message, SmartMeterTelemetry.class);
        UUID deviceId = resolveAndVerifyDeviceId(telemetry.getDeviceId(), session);

        SmartMeter smartMeter = smartMeterRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Device not found: " + deviceId));

        smartMeter.setCurrentPowerConsumption(telemetry.getCurrentPowerConsumption());
        smartMeter.setTotalEnergyConsumed(telemetry.getTotalEnergyConsumed());
        smartMeter.setVoltage(telemetry.getVoltage());
        smartMeter.setCurrent(telemetry.getCurrent());
        smartMeter.setPowerFactor(telemetry.getPowerFactor());
        smartMeter.setFrequency(telemetry.getFrequency());
        smartMeter.setLastSeenAt(Instant.now());

        SmartMeter saved = smartMeterRepository.save(smartMeter);
        nodeCommandDispatcher.reconcileSmartMeterTelemetry(saved);
    }

    void handleHeartBeat(String rawMessage, DeviceSession session) throws IOException {
        requireAuthenticated(session);
        HeartBeat heartbeat = objectMapper.readValue(rawMessage, HeartBeat.class);
        resolveAndVerifyDeviceId(heartbeat.getDeviceId(), session);

        session.touchHeartbeat();
        session.sendMessage(objectMapper.writeValueAsString(Map.of(
                "messageType", "HEARTBEAT_ACK",
                "sessionId", session.getSessionId().toString(),
                "timestamp", session.getLastHeartbeatAt().toString())));
    }

    private void requireAuthenticated(DeviceSession session) {
        if (session == null || !session.isAuthenticated()) {
            throw new UnAuthenticatedDeviceException("Device is unauthenticated");
        }
    }

    private UUID resolveAndVerifyDeviceId(UUID payloadDeviceId, DeviceSession session) {
        if (payloadDeviceId != null && !payloadDeviceId.equals(session.getDeviceId())) {
            throw new UnAuthenticatedDeviceException("Payload deviceId does not match authenticated session");
        }
        return session.getDeviceId();
    }

    private void markNodeOffline(DeviceSession session) {
        try {
            gridNodeRepository.findById(session.getDeviceId()).ifPresent(node -> {
                node.setConnectionStatus(ConnectionStatus.OFFLINE);
                node.setLastSeenAt(session.getLastHeartbeatAt());
                gridNodeRepository.save(node);
            });
        } catch (RuntimeException ignored) {
        }
    }

    private void sendErrorSafely(BufferedWriter writer, DeviceSession session, String reason) {
        try {
            Map<String, String> payload = new LinkedHashMap<>();
            payload.put("messageType", "ERROR");
            payload.put("error", reason == null ? "Request failed" : reason);
            String json = objectMapper.writeValueAsString(payload);
            if (session != null && session.isAuthenticated()) {
                session.sendMessage(json);
            } else {
                sendFrame(writer, payload);
            }
        } catch (IOException | JacksonException ignored) {
        }
    }

    private void sendFrame(BufferedWriter writer, Map<String, String> payload) throws IOException {
        writer.write(objectMapper.writeValueAsString(payload));
        writer.newLine();
        writer.flush();
    }

    private static String readLineBounded(BufferedReader reader, int maxChars) throws IOException {
        StringBuilder sb = new StringBuilder(256);
        int ch;
        while ((ch = reader.read()) != -1) {
            if (ch == '\n') {
                if (!sb.isEmpty() && sb.charAt(sb.length() - 1) == '\r') {
                    sb.deleteCharAt(sb.length() - 1);
                }
                return sb.toString();
            }
            if (sb.length() >= maxChars) {
                throw new IOException("Frame exceeds maximum allowed length of " + maxChars + " characters");
            }
            sb.append((char) ch);
        }
        return sb.isEmpty() ? null : sb.toString();
    }
}
