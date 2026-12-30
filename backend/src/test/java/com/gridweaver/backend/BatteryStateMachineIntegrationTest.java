package com.gridweaver.backend;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.gridweaver.backend.DeviceHandling.ConnectionHandler;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand;
import com.gridweaver.backend.Entity.ControlCommand.CommandStatus;
import com.gridweaver.backend.Entity.GridZone;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SmartMeter.ConsumerType;
import com.gridweaver.backend.Entity.SolarNode;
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
import com.gridweaver.backend.Repository.GridZoneRepository;
import com.gridweaver.backend.Repository.SmartMeterRepository;
import com.gridweaver.backend.Repository.SolarNodeRepository;
import com.gridweaver.backend.Repository.StateTransitionLogRepository;
import com.gridweaver.backend.Service.BatteryStateMachineService;
import com.gridweaver.backend.Service.ConnectionRegistry;
import com.gridweaver.backend.Service.GridBalancingService;
import com.gridweaver.backend.Service.GridZoneAggregationService;
import com.gridweaver.backend.Service.NodeCommandDispatcher;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.enums.TransitionOutcome;
import com.gridweaver.backend.model.BalancingResult;
import com.gridweaver.backend.model.BalancingResult.BalancingMode;
import com.gridweaver.backend.scheduler.GridBalancingScheduler;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
class BatteryStateMachineIntegrationTest {

    @Autowired
    private ConnectionHandler connectionHandler;

    @Autowired
    private ConnectionRegistry connectionRegistry;

    @Autowired
    private NodeCommandDispatcher commandDispatcher;

    @Autowired
    private GridZoneAggregationService aggregationService;

    @Autowired
    private GridBalancingService balancingService;

    @Autowired
    private BatteryStateMachineService stateMachineService;

    @Autowired
    private GridBalancingScheduler balancingScheduler;

    @Autowired
    private BatteryNodeRegistration batteryNodeRegistration;

    @Autowired
    private SolarNodeRegisterationService solarNodeRegistration;

    @Autowired
    private SmartMeterRegistration smartMeterRegistration;

    @Autowired
    private GridZoneRepository gridZoneRepository;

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

    @Autowired
    private ObjectMapper objectMapper;

    private GridZone zone;

    @BeforeEach
    void setup() {
        commandDispatcher.clearRuntimeTracking();
        stateMachineService.clearRuntimeState();
        aggregationService.clear();
        connectionRegistry.closeAll();
        stateTransitionLogRepository.deleteAll();
        controlCommandRepository.deleteAll();
        gridNodeRepository.deleteAll();
        gridZoneRepository.deleteAll();

        GridZone z = new GridZone();
        z.setName("Zone-A");
        z.setLatitude(12.98);
        z.setLongitude(77.58);
        zone = gridZoneRepository.save(z);
    }

    @Test
    void stormFlowDischargesBatteryHandlesDuplicateAckFaultAndRecovery() throws Exception {
        NodeRegistrationResponse solarReg = registerSolar("SM-SOL-1", 100.0);
        NodeRegistrationResponse meterReg = registerMeter("SM-MTR-1", 150.0);
        NodeRegistrationResponse battReg = registerBattery("SM-BAT-1", 80.0);

        UUID batteryId = UUID.fromString(battReg.getDeviceId());

        try (ServerSocket server = new ServerSocket(0);
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> solarServer = executor.submit(() -> acceptOne(server));
            Socket solarClient = new Socket("127.0.0.1", server.getLocalPort());
            BufferedWriter solarOut = writer(solarClient);
            BufferedReader solarIn = reader(solarClient);
            authenticate(solarOut, solarIn, solarReg);

            Future<?> meterServer = executor.submit(() -> acceptOne(server));
            Socket meterClient = new Socket("127.0.0.1", server.getLocalPort());
            BufferedWriter meterOut = writer(meterClient);
            BufferedReader meterIn = reader(meterClient);
            authenticate(meterOut, meterIn, meterReg);

            Future<?> battServer = executor.submit(() -> acceptOne(server));
            Socket battClient = new Socket("127.0.0.1", server.getLocalPort());
            BufferedWriter battOut = writer(battClient);
            BufferedReader battIn = reader(battClient);
            authenticate(battOut, battIn, battReg);

            try (solarClient; solarOut; solarIn; meterClient; meterOut; meterIn; battClient; battOut; battIn) {
                Instant t0 = Instant.now();

                // Initial battery telemetry (IDLE, healthy, 80% SOC)
                sendLine(battOut, String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"BATTERY_NODE\",\"deviceId\":\"%s\",\"storedEnergyKw\":80.0,\"currentChargingPower\":0.0,\"currentDischargingPower\":0.0,\"currentState\":\"IDLE\",\"temperature\":28.0,\"sequenceNumber\":1,\"deviceTimestamp\":\"%s\"}",
                        batteryId, t0));
                // Sudden storm: solar drops to 10 kW while demand spikes to 35 kW (25 kW deficit)
                sendLine(solarOut, String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"SOLAR_NODE\",\"deviceId\":\"%s\",\"currentPowerOutput\":10.0,\"operationalStatus\":\"ACTIVE\",\"sequenceNumber\":1,\"deviceTimestamp\":\"%s\"}",
                        solarReg.getDeviceId(), t0));
                sendLine(meterOut, String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"SMART_METER\",\"deviceId\":\"%s\",\"currentPowerConsumption\":35.0,\"sequenceNumber\":1,\"deviceTimestamp\":\"%s\"}",
                        meterReg.getDeviceId(), t0));

                Thread.sleep(150);

                // Run balancing scheduler cycle -> dispatches DISCHARGE 25 kW
                balancingScheduler.runBalancingCycle();

                JsonNode cmdFrame = objectMapper.readTree(battIn.readLine());
                assertThat(cmdFrame.get("messageType").asString()).isEqualTo("COMMAND");
                assertThat(cmdFrame.get("commandType").asString()).isEqualTo("DISCHARGE");
                assertThat(cmdFrame.get("payload").get("targetPower").asDouble()).isEqualTo(25.0);
                UUID commandId = UUID.fromString(cmdFrame.get("commandId").asString());

                // Send duplicate COMMAND_ACK using status="EXECUTED" format twice
                String ackJson = String.format(
                        "{\"messageType\":\"COMMAND_ACK\",\"commandId\":\"%s\",\"status\":\"EXECUTED\"}",
                        commandId);
                sendLine(battOut, ackJson);
                sendLine(battOut, ackJson);
                Thread.sleep(100);

                ControlCommand executedCmd = controlCommandRepository.findById(commandId).orElseThrow();
                assertThat(executedCmd.getCommandStatus()).isEqualTo(CommandStatus.EXECUTED);
                // Actual currentState must NOT be prematurely overwritten by COMMAND_ACK alone
                assertThat(batteryNodeRepository.findById(batteryId).orElseThrow().getCurrentState())
                        .isEqualTo(BatteryState.IDLE);

                // Confirmed battery telemetry transitions currentState -> DISCHARGING
                sendLine(battOut, String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"BATTERY_NODE\",\"deviceId\":\"%s\",\"storedEnergyKw\":79.0,\"currentChargingPower\":0.0,\"currentDischargingPower\":25.0,\"currentState\":\"DISCHARGING\",\"temperature\":31.0,\"sequenceNumber\":2,\"deviceTimestamp\":\"%s\"}",
                        batteryId, t0.plusSeconds(1)));
                Thread.sleep(100);
                assertThat(stateMachineService.getLogicalState(batteryId)).isEqualTo(BatteryState.DISCHARGING);

                // Fault condition: over-temperature -> enters FAULT, sends emergency STOP
                sendLine(battOut, String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"BATTERY_NODE\",\"deviceId\":\"%s\",\"storedEnergyKw\":78.0,\"currentChargingPower\":0.0,\"currentDischargingPower\":0.0,\"currentState\":\"DISCHARGING\",\"temperature\":75.0,\"sequenceNumber\":3,\"deviceTimestamp\":\"%s\"}",
                        batteryId, t0.plusSeconds(2)));
                JsonNode stopFrame = objectMapper.readTree(battIn.readLine());
                assertThat(stopFrame.get("commandType").asString()).isEqualTo("STOP");
                assertThat(stateMachineService.getLogicalState(batteryId)).isEqualTo(BatteryState.FAULT);

                List<StateTransitionLog> faultLogs = stateTransitionLogRepository
                        .findByBatteryNode_IdAndOutcomeOrderByTimestampDesc(batteryId, TransitionOutcome.FAULT);
                assertThat(faultLogs).isNotEmpty();
                assertThat(faultLogs.get(0).getTriggerEvent()).isEqualTo(BatteryEvent.FAULT_DETECTED);

                // Fault recovery: healthy telemetry with fault=false & IDLE
                sendLine(battOut, String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"BATTERY_NODE\",\"deviceId\":\"%s\",\"storedEnergyKw\":78.0,\"currentChargingPower\":0.0,\"currentDischargingPower\":0.0,\"currentState\":\"IDLE\",\"temperature\":29.0,\"fault\":false,\"sequenceNumber\":4,\"deviceTimestamp\":\"%s\"}",
                        batteryId, t0.plusSeconds(3)));
                Thread.sleep(100);
                assertThat(stateMachineService.getLogicalState(batteryId)).isEqualTo(BatteryState.IDLE);

                List<StateTransitionLog> recoveryLogs = stateTransitionLogRepository
                        .findByBatteryNode_IdAndOutcomeOrderByTimestampDesc(batteryId, TransitionOutcome.RECOVERY);
                assertThat(recoveryLogs).isNotEmpty();
                assertThat(recoveryLogs.get(0).getTriggerEvent()).isEqualTo(BatteryEvent.FAULT_CLEARED);

                // Re-balance after recovery picks battery back up
                BalancingResult rebalanced = balancingService.evaluateZone(zone.getId()).orElseThrow();
                assertThat(rebalanced.mode()).isEqualTo(BalancingMode.DEFICIT_DISCHARGING);
                assertThat(rebalanced.allocatedPowerKw()).isEqualTo(25.0);
            }

            solarServer.get();
            meterServer.get();
            battServer.get();
        }
    }

    @Test
    void executionTimeoutMarksAcknowledgedCommandFailedAndReconcilesStateMismatch() throws Exception {
        NodeRegistrationResponse battReg = registerBattery("SM-BAT-TO", 70.0);
        UUID batteryId = UUID.fromString(battReg.getDeviceId());

        try (ServerSocket server = new ServerSocket(0);
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> serverTask = executor.submit(() -> acceptOne(server));
            try (Socket client = new Socket("127.0.0.1", server.getLocalPort());
                    BufferedWriter out = writer(client);
                    BufferedReader in = reader(client)) {
                authenticate(out, in, battReg);

                sendLine(out, String.format(
                        "{\"messageType\":\"TELEMETRY\",\"deviceType\":\"BATTERY_NODE\",\"deviceId\":\"%s\",\"storedEnergyKw\":70.0,\"currentChargingPower\":0.0,\"currentDischargingPower\":0.0,\"currentState\":\"IDLE\",\"temperature\":26.0,\"sequenceNumber\":1}",
                        batteryId));
                Thread.sleep(80);

                UUID cmdId = stateMachineService.sendEvent(
                        batteryId, BatteryEvent.DISCHARGE_REQUEST, 10.0, "Timeout test").commandId();
                assertThat(cmdId).isNotNull();
                assertThat(objectMapper.readTree(in.readLine()).get("commandId").asString())
                        .isEqualTo(cmdId.toString());

                // Device ACKs, then never switches to DISCHARGING
                sendLine(out, String.format(
                        "{\"messageType\":\"COMMAND_ACK\",\"commandId\":\"%s\",\"status\":\"ACKNOWLEDGED\"}",
                        cmdId));
                Thread.sleep(250);

                commandDispatcher.sweepExpiredCommands();
                assertThat(controlCommandRepository.findById(cmdId).orElseThrow().getCommandStatus())
                        .isEqualTo(CommandStatus.FAILED);

                // After reconciliation timeout (200ms in test config), desiredState aligns back to currentState
                stateMachineService.reconcileMismatchedStates(Instant.now());
                assertThat(batteryNodeRepository.findById(batteryId).orElseThrow().getDesiredState())
                        .isEqualTo(BatteryState.IDLE);
            }
            serverTask.get();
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

    private BufferedWriter writer(Socket socket) throws Exception {
        return new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
    }

    private BufferedReader reader(Socket socket) throws Exception {
        return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
    }

    private void sendLine(BufferedWriter out, String json) throws Exception {
        out.write(json);
        out.newLine();
        out.flush();
    }

    private void authenticate(BufferedWriter out, BufferedReader in, NodeRegistrationResponse reg) throws Exception {
        sendLine(out, String.format(
                "{\"messageType\":\"AUTHENTICATION\",\"deviceId\":\"%s\",\"deviceIdentifier\":\"%s\",\"deviceType\":\"%s\",\"secretToken\":\"%s\"}",
                reg.getDeviceId(), reg.getDeviceIdentifier(), reg.getDeviceType().name(), reg.getSecret_token()));
        assertThat(objectMapper.readTree(in.readLine()).get("status").asString()).isEqualTo("OK");
    }

    private NodeRegistrationResponse registerBattery(String id, double storedEnergy) {
        BatteryNodeRegistrationRequest req = new BatteryNodeRegistrationRequest();
        req.setDeviceIdentifier(id);
        req.setEnergyCapacity(100.0);
        req.setMaxChargingPower(25.0);
        req.setMaxDischargingPower(25.0);
        req.setMinChargeThreshold(20.0);
        req.setMaxChargeThreshold(95.0);
        req.setChargingEfficiency(0.95);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        NodeRegistrationResponse reg = batteryNodeRegistration.registerBatteryNode(req);
        BatteryNode node = batteryNodeRepository.findById(UUID.fromString(reg.getDeviceId())).orElseThrow();
        node.setGridZone(zone);
        node.setStoredEnergy(storedEnergy);
        batteryNodeRepository.save(node);
        return reg;
    }

    private NodeRegistrationResponse registerSolar(String id, double ratedPower) {
        SolarNodeRegistrationRequest req = new SolarNodeRegistrationRequest();
        req.setDeviceIdentifier(id);
        req.setRatedPower(ratedPower);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        NodeRegistrationResponse reg = solarNodeRegistration.registerSolarNode(req);
        SolarNode node = solarNodeRepository.findById(UUID.fromString(reg.getDeviceId())).orElseThrow();
        node.setGridZone(zone);
        solarNodeRepository.save(node);
        return reg;
    }

    private NodeRegistrationResponse registerMeter(String id, double maxLoad) {
        SmartMeterRegistrationRequest req = new SmartMeterRegistrationRequest();
        req.setDeviceIdentifier(id);
        req.setConsumerType(ConsumerType.COMMERCIAL);
        req.setMaxLoad(maxLoad);
        req.setVoltage(230.0);
        req.setCurrent(0.0);
        req.setPowerFactor(0.98);
        req.setFrequency(50.0);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        NodeRegistrationResponse reg = smartMeterRegistration.registerSmartMeter(req);
        SmartMeter node = smartMeterRepository.findById(UUID.fromString(reg.getDeviceId())).orElseThrow();
        node.setGridZone(zone);
        smartMeterRepository.save(node);
        return reg;
    }
}
