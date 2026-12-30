package com.gridweaver.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.gridweaver.backend.DeviceHandling.ConnectionHandler;
import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand;
import com.gridweaver.backend.Entity.ControlCommand.CommandStatus;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SmartMeter.ConsumerType;
import com.gridweaver.backend.Entity.SmartMeter.LoadControlState;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.Entity.StateTransitionLog;
import com.gridweaver.backend.NodeRegistration.BatteryNodeRegistration;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Request.BatteryNodeRegistrationRequest;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SmartMeterRegistrationRequest;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SolarNodeRegistrationRequest;
import com.gridweaver.backend.NodeRegistration.SmartMeterRegistration;
import com.gridweaver.backend.NodeRegistration.SolarNodeRegisterationService;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.ControlCommandRepository;
import com.gridweaver.backend.Repository.GridNodeRepository;
import com.gridweaver.backend.Repository.SmartMeterRepository;
import com.gridweaver.backend.Repository.SolarNodeRepository;
import com.gridweaver.backend.Repository.StateTransitionLogRepository;
import com.gridweaver.backend.Service.ConnectionRegistry;
import com.gridweaver.backend.Service.NodeCommandDispatcher;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
class NodeCommandServicesIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ConnectionHandler connectionHandler;

    @Autowired
    private ConnectionRegistry connectionRegistry;

    @Autowired
    private NodeCommandDispatcher nodeCommandDispatcher;

    @Autowired
    private BatteryNodeRegistration batteryNodeRegistration;

    @Autowired
    private SolarNodeRegisterationService solarNodeRegistrationService;

    @Autowired
    private SmartMeterRegistration smartMeterRegistration;

    @Autowired
    private GridNodeRepository gridNodeRepository;

    @Autowired
    private BatteryNodeRepository batteryNodeRepository;

    @Autowired
    private SolarNodeRepository solarNodeRepository;

    @Autowired
    private SmartMeterRepository smartMeterRepository;

    @Autowired
    private ControlCommandRepository controlCommandRepository;

    @Autowired
    private StateTransitionLogRepository stateTransitionLogRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        nodeCommandDispatcher.clearRuntimeTracking();
        connectionRegistry.closeAll();
        stateTransitionLogRepository.deleteAll();
        controlCommandRepository.deleteAll();
        gridNodeRepository.deleteAll();
    }

    @Test
    void batteryCommandFullLifecycleAckTelemetryTransitionAndAuditLog() throws Exception {
        NodeRegistrationResponse reg = registerBattery("BATT-CMD-001", 60.0);
        UUID deviceId = UUID.fromString(reg.getDeviceId());

        try (ServerSocket server = new ServerSocket(0);
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> serverTask = executor.submit(() -> acceptOne(server));

            try (Socket client = new Socket("127.0.0.1", server.getLocalPort());
                    BufferedWriter out = new BufferedWriter(
                            new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {

                authenticate(out, in, reg);

                String reqBody = """
                        {
                          "commandType": "DISCHARGE",
                          "targetPower": 15.0,
                          "reason": "Zone A grid load > 80%"
                        }
                        """;

                MvcResult res = mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(reqBody))
                        .andExpect(status().isAccepted())
                        .andExpect(jsonPath("$.commandStatus").value("SENT"))
                        .andExpect(jsonPath("$.commandType").value("DISCHARGE"))
                        .andReturn();

                ControlCommandResponse dispatched = objectMapper.readValue(
                        res.getResponse().getContentAsString(),
                        ControlCommandResponse.class);
                UUID commandId = dispatched.getCommandId();

                // Verify overlapping active command is rejected with 409 Conflict
                mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(reqBody))
                        .andExpect(status().isConflict());

                // Device reads the COMMAND frame sent by BatteryCommandService
                JsonNode cmdFrame = objectMapper.readTree(in.readLine());
                assertThat(cmdFrame.get("messageType").asString()).isEqualTo("COMMAND");
                assertThat(cmdFrame.get("commandId").asString()).isEqualTo(commandId.toString());
                assertThat(cmdFrame.get("deviceType").asString()).isEqualTo("BATTERY_NODE");
                assertThat(cmdFrame.get("commandType").asString()).isEqualTo("DISCHARGE");
                assertThat(cmdFrame.get("requestedState").asString()).isEqualTo("DISCHARGING");

                // Device sends COMMAND_ACK -> status must move to ACKNOWLEDGED, currentState still IDLE
                out.write(String.format(
                        "{\"messageType\":\"COMMAND_ACK\",\"commandId\":\"%s\",\"deviceId\":\"%s\",\"accepted\":true}",
                        commandId, deviceId));
                out.newLine();
                out.flush();

                Thread.sleep(100);
                ControlCommand acked = controlCommandRepository.findById(commandId).orElseThrow();
                assertThat(acked.getCommandStatus()).isEqualTo(CommandStatus.ACKNOWLEDGED);

                BatteryNode beforeTelemetry = batteryNodeRepository.findById(deviceId).orElseThrow();
                assertThat(beforeTelemetry.getDesiredState()).isEqualTo(BatteryState.DISCHARGING);
                assertThat(beforeTelemetry.getCurrentState()).isEqualTo(BatteryState.IDLE);

                // Device sends BatteryTelemetry confirming DISCHARGING -> moves to EXECUTED + logs transition
                out.write(String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"BATTERY_NODE\",\"deviceId\":\"%s\",\"storedEnergyKw\":58.0,\"currentChargingPower\":0.0,\"currentDischargingPower\":15.0,\"totalEnergyCharged\":100.0,\"totalEnergyDischarged\":20.0,\"currentState\":\"DISCHARGING\",\"temperature\":29.0}",
                        deviceId));
                out.newLine();
                out.flush();

                Thread.sleep(100);
                ControlCommand executed = controlCommandRepository.findById(commandId).orElseThrow();
                assertThat(executed.getCommandStatus()).isEqualTo(CommandStatus.EXECUTED);
                assertThat(nodeCommandDispatcher.getPendingCommandCount()).isZero();

                List<StateTransitionLog> logs = stateTransitionLogRepository.findByBatteryNode_IdOrderByTimestampDesc(deviceId);
                assertThat(logs).hasSize(1);
                assertThat(logs.get(0).getBatteryState()).isEqualTo(BatteryState.IDLE);
                assertThat(logs.get(0).getNewState()).isEqualTo(BatteryState.DISCHARGING);
                assertThat(logs.get(0).getControlCommand().getId()).isEqualTo(commandId);

                mockMvc.perform(get("/api/v1/commands/{commandId}", commandId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.commandStatus").value("EXECUTED"));
            }
            serverTask.get();
        }
    }

    @Test
    void batteryGuardsRejectionTimeoutRetryAndDisconnectHandling() throws Exception {
        NodeRegistrationResponse reg = registerBattery("BATT-CMD-002", 5.0);
        UUID deviceId = UUID.fromString(reg.getDeviceId());

        // Offline battery rejected with 409 Conflict
        mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"commandType\":\"STOP\"}"))
                .andExpect(status().isConflict());

        try (ServerSocket server = new ServerSocket(0);
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> serverTask = executor.submit(() -> acceptOne(server));

            try (Socket client = new Socket("127.0.0.1", server.getLocalPort());
                    BufferedWriter out = new BufferedWriter(
                            new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {

                authenticate(out, in, reg);

                // Stored energy (5.0) <= minChargeThreshold (10.0) -> DISCHARGE rejected with 409
                mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"DISCHARGE\",\"targetPower\":10.0}"))
                        .andExpect(status().isConflict());

                // targetPower > maxChargingPower (25.0) -> 400 Bad Request
                mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"CHARGE\",\"targetPower\":40.0}"))
                        .andExpect(status().isBadRequest());

                // 1. Device rejects CHARGE command via COMMAND_ACK(accepted=false)
                MvcResult rejectedRes = mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"CHARGE\",\"targetPower\":10.0}"))
                        .andExpect(status().isAccepted())
                        .andReturn();
                UUID rejectedId = objectMapper.readValue(
                        rejectedRes.getResponse().getContentAsString(),
                        ControlCommandResponse.class).getCommandId();
                assertThat(objectMapper.readTree(in.readLine()).get("commandId").asString())
                        .isEqualTo(rejectedId.toString());

                out.write(String.format(
                        "{\"messageType\":\"COMMAND_ACK\",\"commandId\":\"%s\",\"accepted\":false,\"reason\":\"Inverter busy\"}",
                        rejectedId));
                out.newLine();
                out.flush();

                Thread.sleep(100);
                ControlCommand failed = controlCommandRepository.findById(rejectedId).orElseThrow();
                assertThat(failed.getCommandStatus()).isEqualTo(CommandStatus.FAILED);
                assertThat(failed.getFailureReason()).isEqualTo("Inverter busy");

                // 2. Timeout -> Retry (maxRetries=1) -> TIMED_OUT
                MvcResult timeoutRes = mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"CHARGE\",\"targetPower\":10.0}"))
                        .andExpect(status().isAccepted())
                        .andReturn();
                UUID timeoutId = objectMapper.readValue(
                        timeoutRes.getResponse().getContentAsString(),
                        ControlCommandResponse.class).getCommandId();
                assertThat(objectMapper.readTree(in.readLine()).get("commandId").asString())
                        .isEqualTo(timeoutId.toString());

                Thread.sleep(200);
                nodeCommandDispatcher.sweepExpiredCommands(); // triggers retry 1

                JsonNode retriedFrame = objectMapper.readTree(in.readLine());
                assertThat(retriedFrame.get("commandId").asString()).isEqualTo(timeoutId.toString());
                assertThat(controlCommandRepository.findById(timeoutId).orElseThrow().getRetryCount()).isEqualTo(1);

                Thread.sleep(200);
                nodeCommandDispatcher.sweepExpiredCommands(); // exhausts retries -> TIMED_OUT
                assertThat(controlCommandRepository.findById(timeoutId).orElseThrow().getCommandStatus())
                        .isEqualTo(CommandStatus.TIMED_OUT);

                // 3. Disconnect before ACK immediately fails in-flight command
                MvcResult disconnectRes = mockMvc.perform(post("/api/v1/commands/battery/{deviceId}", deviceId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"STOP\"}"))
                        .andExpect(status().isAccepted())
                        .andReturn();
                UUID disconnectId = objectMapper.readValue(
                        disconnectRes.getResponse().getContentAsString(),
                        ControlCommandResponse.class).getCommandId();
                assertThat(objectMapper.readTree(in.readLine()).get("commandId").asString())
                        .isEqualTo(disconnectId.toString());
            }
            serverTask.get();

            UUID lastCommandId = controlCommandRepository.findByGridNode_IdOrderByCreatedAtDesc(deviceId)
                    .get(0).getId();
            assertThat(controlCommandRepository.findById(lastCommandId).orElseThrow().getCommandStatus())
                    .isEqualTo(CommandStatus.FAILED);
            assertThat(nodeCommandDispatcher.getPendingCommandCount()).isZero();
        }
    }

    @Test
    void solarAndSmartMeterCommandsLifecycle() throws Exception {
        NodeRegistrationResponse solarReg = registerSolar("SOLAR-CMD-001", 20.0);
        NodeRegistrationResponse meterReg = registerSmartMeter("METER-CMD-001", 10.0);
        UUID solarId = UUID.fromString(solarReg.getDeviceId());
        UUID meterId = UUID.fromString(meterReg.getDeviceId());

        try (ServerSocket server = new ServerSocket(0);
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> solarServer = executor.submit(() -> acceptOne(server));
            Socket solarClient = new Socket("127.0.0.1", server.getLocalPort());
            BufferedWriter solarOut = new BufferedWriter(
                    new OutputStreamWriter(solarClient.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader solarIn = new BufferedReader(
                    new InputStreamReader(solarClient.getInputStream(), StandardCharsets.UTF_8));
            authenticate(solarOut, solarIn, solarReg);

            Future<?> meterServer = executor.submit(() -> acceptOne(server));
            Socket meterClient = new Socket("127.0.0.1", server.getLocalPort());
            BufferedWriter meterOut = new BufferedWriter(
                    new OutputStreamWriter(meterClient.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader meterIn = new BufferedReader(
                    new InputStreamReader(meterClient.getInputStream(), StandardCharsets.UTF_8));
            authenticate(meterOut, meterIn, meterReg);

            try (solarClient; solarOut; solarIn; meterClient; meterOut; meterIn) {
                // Solar CURTAIL_GENERATION validation error above ratedPower
                mockMvc.perform(post("/api/v1/commands/solar/{deviceId}", solarId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"CURTAIL_GENERATION\",\"targetPower\":25.0}"))
                        .andExpect(status().isBadRequest());

                // Solar CURTAIL_GENERATION -> ACK -> Telemetry reconciliation
                MvcResult solarRes = mockMvc.perform(post("/api/v1/commands/solar/{deviceId}", solarId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"CURTAIL_GENERATION\",\"targetPower\":8.0,\"reason\":\"Over-generation\"}"))
                        .andExpect(status().isAccepted())
                        .andReturn();
                UUID solarCmdId = objectMapper.readValue(
                        solarRes.getResponse().getContentAsString(),
                        ControlCommandResponse.class).getCommandId();

                JsonNode solarCmd = objectMapper.readTree(solarIn.readLine());
                assertThat(solarCmd.get("commandType").asString()).isEqualTo("CURTAIL_GENERATION");
                assertThat(solarCmd.get("requestedState").asString()).isEqualTo("ACTIVE");

                solarOut.write(String.format(
                        "{\"messageType\":\"COMMAND_ACK\",\"commandId\":\"%s\",\"accepted\":true}",
                        solarCmdId));
                solarOut.newLine();
                solarOut.flush();

                solarOut.write(String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"SOLAR_NODE\",\"deviceId\":\"%s\",\"currentPowerOutput\":7.5,\"totalEnergyGenerated\":50.0,\"temperature\":34.0,\"operationalStatus\":\"ACTIVE\"}",
                        solarId));
                solarOut.newLine();
                solarOut.flush();

                Thread.sleep(100);
                assertThat(controlCommandRepository.findById(solarCmdId).orElseThrow().getCommandStatus())
                        .isEqualTo(CommandStatus.EXECUTED);
                SolarNode updatedSolar = solarNodeRepository.findById(solarId).orElseThrow();
                assertThat(updatedSolar.getDesiredStatus()).isEqualTo(OperationalStatus.ACTIVE);
                assertThat(updatedSolar.getTargetPowerLimit()).isEqualTo(8.0);

                // SmartMeter LIMIT_LOAD -> ACK -> Telemetry reconciliation
                MvcResult meterRes = mockMvc.perform(post("/api/v1/commands/smart-meter/{deviceId}", meterId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"LIMIT_LOAD\",\"targetPower\":4.5,\"reason\":\"Peak shaving\"}"))
                        .andExpect(status().isAccepted())
                        .andReturn();
                UUID meterCmdId = objectMapper.readValue(
                        meterRes.getResponse().getContentAsString(),
                        ControlCommandResponse.class).getCommandId();

                JsonNode meterCmd = objectMapper.readTree(meterIn.readLine());
                assertThat(meterCmd.get("commandType").asString()).isEqualTo("LIMIT_LOAD");
                assertThat(meterCmd.get("requestedState").asString()).isEqualTo("LIMITED");

                meterOut.write(String.format(
                        "{\"messageType\":\"COMMAND_ACK\",\"commandId\":\"%s\",\"accepted\":true}",
                        meterCmdId));
                meterOut.newLine();
                meterOut.flush();

                meterOut.write(String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"SMART_METER\",\"deviceId\":\"%s\",\"currentPowerConsumption\":4.2,\"totalEnergyConsumed\":120.0,\"voltage\":230.0,\"current\":18.2,\"powerFactor\":0.98,\"frequency\":50.0}",
                        meterId));
                meterOut.newLine();
                meterOut.flush();

                Thread.sleep(100);
                assertThat(controlCommandRepository.findById(meterCmdId).orElseThrow().getCommandStatus())
                        .isEqualTo(CommandStatus.EXECUTED);
                SmartMeter updatedMeter = smartMeterRepository.findById(meterId).orElseThrow();
                assertThat(updatedMeter.getLoadControlState()).isEqualTo(LoadControlState.LIMITED);
                assertThat(updatedMeter.getLoadLimitKw()).isEqualTo(4.5);

                // SmartMeter RESTORE_LOAD -> ACK -> Telemetry reconciliation
                MvcResult restoreRes = mockMvc.perform(post("/api/v1/commands/smart-meter/{deviceId}", meterId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"commandType\":\"RESTORE_LOAD\",\"reason\":\"Peak ended\"}"))
                        .andExpect(status().isAccepted())
                        .andReturn();
                UUID restoreCmdId = objectMapper.readValue(
                        restoreRes.getResponse().getContentAsString(),
                        ControlCommandResponse.class).getCommandId();
                assertThat(objectMapper.readTree(meterIn.readLine()).get("commandType").asString())
                        .isEqualTo("RESTORE_LOAD");

                meterOut.write(String.format(
                        "{\"messageType\":\"COMMAND_ACK\",\"commandId\":\"%s\",\"accepted\":true}",
                        restoreCmdId));
                meterOut.newLine();
                meterOut.flush();
                Thread.sleep(60);

                meterOut.write(String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"SMART_METER\",\"deviceId\":\"%s\",\"currentPowerConsumption\":6.8,\"totalEnergyConsumed\":121.0,\"voltage\":230.0,\"current\":29.5,\"powerFactor\":0.98,\"frequency\":50.0}",
                        meterId));
                meterOut.newLine();
                meterOut.flush();

                Thread.sleep(100);
                assertThat(controlCommandRepository.findById(restoreCmdId).orElseThrow().getCommandStatus())
                        .isEqualTo(CommandStatus.EXECUTED);
                assertThat(smartMeterRepository.findById(meterId).orElseThrow().getLoadControlState())
                        .isEqualTo(LoadControlState.NORMAL);
            }

            solarServer.get();
            meterServer.get();
        }
    }

    private void acceptOne(ServerSocket server) {
        try {
            Socket accepted = server.accept();
            connectionRegistry.registerRawSocket(accepted);
            connectionHandler.handle(accepted);
        } catch (Exception ignored) {
        }
    }

    private void authenticate(BufferedWriter out, BufferedReader in, NodeRegistrationResponse reg) throws Exception {
        out.write(String.format(
                "{\"messageType\":\"AUTHENTICATION\",\"deviceId\":\"%s\",\"deviceIdentifier\":\"%s\",\"deviceType\":\"%s\",\"secretToken\":\"%s\"}",
                reg.getDeviceId(), reg.getDeviceIdentifier(), reg.getDeviceType().name(), reg.getSecret_token()));
        out.newLine();
        out.flush();
        JsonNode authResp = objectMapper.readTree(in.readLine());
        assertThat(authResp.get("status").asString()).isEqualTo("OK");
    }

    private NodeRegistrationResponse registerBattery(String identifier, double initialStoredEnergy) {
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
        NodeRegistrationResponse reg = batteryNodeRegistration.registerBatteryNode(req);

        BatteryNode node = batteryNodeRepository.findById(UUID.fromString(reg.getDeviceId())).orElseThrow();
        node.setStoredEnergy(initialStoredEnergy);
        batteryNodeRepository.save(node);
        return reg;
    }

    private NodeRegistrationResponse registerSolar(String identifier, double ratedPower) {
        SolarNodeRegistrationRequest req = new SolarNodeRegistrationRequest();
        req.setDeviceIdentifier(identifier);
        req.setRatedPower(ratedPower);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        return solarNodeRegistrationService.registerSolarNode(req);
    }

    private NodeRegistrationResponse registerSmartMeter(String identifier, double maxLoad) {
        SmartMeterRegistrationRequest req = new SmartMeterRegistrationRequest();
        req.setDeviceIdentifier(identifier);
        req.setConsumerType(ConsumerType.RESIDENTIAL);
        req.setMaxLoad(maxLoad);
        req.setVoltage(230.0);
        req.setCurrent(0.0);
        req.setPowerFactor(0.98);
        req.setFrequency(50.0);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        return smartMeterRegistration.registerSmartMeter(req);
    }
}
