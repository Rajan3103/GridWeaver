package com.gridweaver.backend;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.gridweaver.backend.DeviceHandling.ConnectionHandler;
import com.gridweaver.backend.DeviceHandling.DeviceSession;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.GridNode.ConnectionStatus;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.NodeRegistration.BatteryNodeRegistration;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Request.BatteryNodeRegistrationRequest;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SolarNodeRegistrationRequest;
import com.gridweaver.backend.NodeRegistration.SolarNodeRegisterationService;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.ControlCommandRepository;
import com.gridweaver.backend.Repository.GridNodeRepository;
import com.gridweaver.backend.Repository.SolarNodeRepository;
import com.gridweaver.backend.Repository.StateTransitionLogRepository;
import com.gridweaver.backend.Service.ConnectionRegistry;
import com.gridweaver.backend.Service.NodeCommandDispatcher;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
class SocketAuthAndSessionIntegrationTest {

    @Autowired
    private ConnectionHandler connectionHandler;

    @Autowired
    private ConnectionRegistry connectionRegistry;

    @Autowired
    private BatteryNodeRegistration batteryNodeRegistration;

    @Autowired
    private SolarNodeRegisterationService solarNodeRegistrationService;

    @Autowired
    private GridNodeRepository gridNodeRepository;

    @Autowired
    private BatteryNodeRepository batteryNodeRepository;

    @Autowired
    private SolarNodeRepository solarNodeRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ControlCommandRepository controlCommandRepository;

    @Autowired
    private StateTransitionLogRepository stateTransitionLogRepository;

    @Autowired
    private NodeCommandDispatcher nodeCommandDispatcher;

    @BeforeEach
    void cleanup() {
        nodeCommandDispatcher.clearRuntimeTracking();
        connectionRegistry.closeAll();
        stateTransitionLogRepository.deleteAll();
        controlCommandRepository.deleteAll();
        gridNodeRepository.deleteAll();
    }

    @Test
    void authenticatesStreamsTelemetryHeartbeatsAndMarksOfflineOnDisconnect() throws Exception {
        NodeRegistrationResponse reg = registerSampleBattery("BATT-SOCK-001");
        UUID deviceId = UUID.fromString(reg.getDeviceId());

        try (ServerSocket server = new ServerSocket(0);
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> serverTask = executor.submit(() -> {
                try {
                    Socket accepted = server.accept();
                    connectionRegistry.registerRawSocket(accepted);
                    connectionHandler.handle(accepted);
                } catch (Exception ignored) {
                }
            });

            try (Socket client = new Socket("127.0.0.1", server.getLocalPort());
                    BufferedWriter out = new BufferedWriter(
                            new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {

                String authPayload = String.format(
                        "{\"messageType\":\"AUTHENTICATION\",\"deviceId\":\"%s\",\"deviceIdentifier\":\"%s\",\"deviceType\":\"BATTERY_NODE\",\"secretToken\":\"%s\"}",
                        deviceId, reg.getDeviceIdentifier(), reg.getSecret_token());
                out.write(authPayload);
                out.newLine();
                out.flush();

                JsonNode authResp = objectMapper.readTree(in.readLine());
                assertThat(authResp.get("messageType").asString()).isEqualTo("AUTH_RESULT");
                assertThat(authResp.get("status").asString()).isEqualTo("OK");
                assertThat(connectionRegistry.getActiveSessionCount()).isEqualTo(1);

                BatteryNode onlineNode = batteryNodeRepository.findById(deviceId).orElseThrow();
                assertThat(onlineNode.getConnectionStatus()).isEqualTo(ConnectionStatus.ONLINE);

                String heartbeatPayload = String.format(
                        "{\"messageType\":\"HEARTBEAT\",\"deviceId\":\"%s\",\"deviceType\":\"BATTERY_NODE\"}",
                        deviceId);
                out.write(heartbeatPayload);
                out.newLine();
                out.flush();

                JsonNode hbResp = objectMapper.readTree(in.readLine());
                assertThat(hbResp.get("messageType").asString()).isEqualTo("HEARTBEAT_ACK");

                String telemetryPayload = String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"BATTERY_NODE\",\"deviceId\":\"%s\",\"storedEnergyKw\":64.5,\"currentChargingPower\":0.0,\"currentDischargingPower\":12.0,\"totalEnergyCharged\":150.0,\"totalEnergyDischarged\":40.0,\"currentState\":\"DISCHARGING\",\"temperature\":31.2}",
                        deviceId);
                out.write(telemetryPayload);
                out.newLine();
                out.flush();

                Thread.sleep(150);
                BatteryNode updated = batteryNodeRepository.findById(deviceId).orElseThrow();
                assertThat(updated.getStoredEnergy()).isEqualTo(64.5);
                assertThat(updated.getCurrentState()).isEqualTo(BatteryState.DISCHARGING);
            }

            serverTask.get();
        }

        assertThat(connectionRegistry.getActiveSessionCount()).isZero();
        BatteryNode offlineNode = batteryNodeRepository.findById(deviceId).orElseThrow();
        assertThat(offlineNode.getConnectionStatus()).isEqualTo(ConnectionStatus.OFFLINE);
    }

    @Test
    void rejectsWrongTokenUnauthenticatedTelemetryAndSpoofedDeviceId() throws Exception {
        NodeRegistrationResponse solarReg = registerSampleSolar("SOLAR-SOCK-001");
        NodeRegistrationResponse batteryReg = registerSampleBattery("BATT-SOCK-002");

        try (ServerSocket server = new ServerSocket(0);
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

            // 1. Wrong secret token
            Future<?> t1 = executor.submit(() -> acceptOne(server));
            try (Socket client = new Socket("127.0.0.1", server.getLocalPort());
                    BufferedWriter out = new BufferedWriter(
                            new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {
                out.write(String.format(
                        "{\"messageType\":\"AUTHENTICATION\",\"deviceId\":\"%s\",\"deviceType\":\"SOLAR_NODE\",\"secretToken\":\"wrong-token\"}",
                        solarReg.getDeviceId()));
                out.newLine();
                out.flush();

                JsonNode err = objectMapper.readTree(in.readLine());
                assertThat(err.get("messageType").asString()).isEqualTo("ERROR");
                assertThat(err.get("error").asString()).contains("Invalid device credentials");
            }
            t1.get();
            assertThat(connectionRegistry.getActiveSessionCount()).isZero();

            // 2. Unauthenticated telemetry attempt
            Future<?> t2 = executor.submit(() -> acceptOne(server));
            try (Socket client = new Socket("127.0.0.1", server.getLocalPort());
                    BufferedWriter out = new BufferedWriter(
                            new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {
                out.write(String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"SOLAR_NODE\",\"deviceId\":\"%s\",\"currentPowerOutput\":5.0}",
                        solarReg.getDeviceId()));
                out.newLine();
                out.flush();

                JsonNode err = objectMapper.readTree(in.readLine());
                assertThat(err.get("messageType").asString()).isEqualTo("ERROR");
                assertThat(err.get("error").asString()).contains("unauthenticated");
            }
            t2.get();

            // 3. Authenticated as Solar, attempts to send telemetry with Battery's deviceId
            Future<?> t3 = executor.submit(() -> acceptOne(server));
            try (Socket client = new Socket("127.0.0.1", server.getLocalPort());
                    BufferedWriter out = new BufferedWriter(
                            new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {
                out.write(String.format(
                        "{\"messageType\":\"AUTHENTICATION\",\"deviceId\":\"%s\",\"deviceType\":\"SOLAR_NODE\",\"secretToken\":\"%s\"}",
                        solarReg.getDeviceId(), solarReg.getSecret_token()));
                out.newLine();
                out.flush();
                assertThat(objectMapper.readTree(in.readLine()).get("status").asString()).isEqualTo("OK");

                out.write(String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"SOLAR_NODE\",\"deviceId\":\"%s\",\"currentPowerOutput\":9.9}",
                        batteryReg.getDeviceId()));
                out.newLine();
                out.flush();

                JsonNode err = objectMapper.readTree(in.readLine());
                assertThat(err.get("messageType").asString()).isEqualTo("ERROR");
                assertThat(err.get("error").asString()).contains("does not match authenticated session");
            }
            t3.get();

            SolarNode solar = solarNodeRepository.findById(UUID.fromString(solarReg.getDeviceId())).orElseThrow();
            assertThat(solar.getOperationalStatus()).isEqualTo(OperationalStatus.INACTIVE);
            assertThat(solar.getCurrentPowerOutput()).isEqualTo(0.0);
        }
    }

    @Test
    void reconnectDoesNotLoseNewSessionWhenOldSessionUnregistersLate() {
        UUID deviceId = UUID.randomUUID();
        DeviceSession oldSession = new DeviceSession(
                UUID.randomUUID(),
                deviceId,
                "DEV-RECONNECT-1",
                NodeRegistrationResponse.DeviceType.SOLAR_NODE,
                null,
                null);
        DeviceSession newSession = new DeviceSession(
                UUID.randomUUID(),
                deviceId,
                "DEV-RECONNECT-1",
                NodeRegistrationResponse.DeviceType.SOLAR_NODE,
                null,
                null);

        connectionRegistry.registerAuthenticatedSession(oldSession);
        connectionRegistry.registerAuthenticatedSession(newSession);

        assertThat(oldSession.isClosed()).isTrue();
        assertThat(connectionRegistry.unregisterSession(oldSession)).isFalse();
        assertThat(connectionRegistry.getSessionByDeviceId(deviceId)).contains(newSession);
        assertThat(connectionRegistry.getActiveSessionCount()).isEqualTo(1);

        assertThat(connectionRegistry.unregisterSession(newSession)).isTrue();
        assertThat(connectionRegistry.getActiveSessionCount()).isZero();
    }

    private void acceptOne(ServerSocket server) {
        try {
            Socket accepted = server.accept();
            connectionRegistry.registerRawSocket(accepted);
            connectionHandler.handle(accepted);
        } catch (Exception ignored) {
        }
    }

    private NodeRegistrationResponse registerSampleBattery(String identifier) {
        BatteryNodeRegistrationRequest req = new BatteryNodeRegistrationRequest();
        req.setDeviceIdentifier(identifier);
        req.setEnergyCapacity(100.0);
        req.setMaxChargingPower(25.0);
        req.setMaxDischargingPower(25.0);
        req.setMinChargeThreshold(10.0);
        req.setMaxChargeThreshold(90.0);
        req.setChargingEfficiency(0.95);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        return batteryNodeRegistration.registerBatteryNode(req);
    }

    private NodeRegistrationResponse registerSampleSolar(String identifier) {
        SolarNodeRegistrationRequest req = new SolarNodeRegistrationRequest();
        req.setDeviceIdentifier(identifier);
        req.setRatedPower(15.0);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        return solarNodeRegistrationService.registerSolarNode(req);
    }
}
