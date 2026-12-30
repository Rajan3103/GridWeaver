package com.gridweaver.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Entity.GridZone;
import com.gridweaver.backend.NodeRegistration.BatteryNodeRegistration;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Request.BatteryNodeRegistrationRequest;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.ControlCommandRepository;
import com.gridweaver.backend.Repository.GridNodeRepository;
import com.gridweaver.backend.Repository.GridZoneRepository;
import com.gridweaver.backend.Repository.StateTransitionLogRepository;
import com.gridweaver.backend.Service.BatteryStateMachineService;
import com.gridweaver.backend.Service.ConnectionRegistry;
import com.gridweaver.backend.Service.GridBalancingService;
import com.gridweaver.backend.Service.GridZoneAggregationService;
import com.gridweaver.backend.Service.NodeCommandDispatcher;
import com.gridweaver.backend.DeviceHandling.DeviceSession;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.model.BalancingResult;
import com.gridweaver.backend.model.BalancingResult.BalancingMode;
import com.gridweaver.backend.model.BatteryMetrics;
import com.gridweaver.backend.model.BatteryTransitionContext;
import com.gridweaver.backend.model.BatteryTransitionResult;
import com.gridweaver.backend.model.ZoneSnapshot;
import com.gridweaver.backend.statemachine.guard.ChargingGuard;
import com.gridweaver.backend.statemachine.guard.DischargingGuard;
import com.gridweaver.backend.statemachine.guard.FaultRecoveryGuard;

import java.io.BufferedWriter;
import java.io.StringWriter;

@SpringBootTest
class GridZoneAggregationAndBalancingTest {

    @Autowired
    private GridZoneAggregationService aggregationService;

    @Autowired
    private GridBalancingService balancingService;

    @Autowired
    private BatteryStateMachineService stateMachineService;

    @Autowired
    private GridBalancingProperties properties;

    @Autowired
    private ConnectionRegistry connectionRegistry;

    @Autowired
    private NodeCommandDispatcher commandDispatcher;

    @Autowired
    private BatteryNodeRegistration batteryNodeRegistration;

    @Autowired
    private BatteryNodeRepository batteryNodeRepository;

    @Autowired
    private GridNodeRepository gridNodeRepository;

    @Autowired
    private GridZoneRepository gridZoneRepository;

    @Autowired
    private ControlCommandRepository controlCommandRepository;

    @Autowired
    private StateTransitionLogRepository stateTransitionLogRepository;

    @Autowired
    private ChargingGuard chargingGuard;

    @Autowired
    private DischargingGuard dischargingGuard;

    @Autowired
    private FaultRecoveryGuard faultRecoveryGuard;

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
        z.setName("Zone-Test");
        z.setLatitude(12.97);
        z.setLongitude(77.59);
        zone = gridZoneRepository.save(z);
    }

    @Test
    void duplicateAndOutOfOrderTelemetryAndSmartMeterDisconnectKeepAggregateConsistent() {
        UUID zoneId = zone.getId();
        UUID solarId = UUID.randomUUID();
        UUID meterId = UUID.randomUUID();
        UUID session1 = UUID.randomUUID();
        UUID session2 = UUID.randomUUID();
        Instant t1 = Instant.now();

        assertThat(aggregationService.recordSolarReading(zoneId, solarId, 40.0, true, 1L, session1, t1)).isTrue();
        // Duplicate seq within same session ignored
        assertThat(aggregationService.recordSolarReading(zoneId, solarId, 99.0, true, 1L, session1, t1.plusSeconds(1))).isFalse();
        // Out-of-order older timestamp ignored
        assertThat(aggregationService.recordSolarReading(zoneId, solarId, 10.0, true, 2L, session1, t1.minusSeconds(5))).isFalse();
        // Newer reading applies incremental delta (40 -> 55)
        assertThat(aggregationService.recordSolarReading(zoneId, solarId, 55.0, true, 3L, session1, t1.plusSeconds(2))).isTrue();
        // Reconnect with new session resets sequence number to 1
        assertThat(aggregationService.recordSolarReading(zoneId, solarId, 60.0, true, 1L, session2, t1.plusSeconds(3))).isTrue();

        assertThat(aggregationService.recordSmartMeterReading(zoneId, meterId, 35.0, true, 1L, session1, t1)).isTrue();
        // Disconnected smart meter must NOT drop consumer demand to 0
        aggregationService.markDeviceDisconnected(meterId);

        ZoneSnapshot snapshot = aggregationService.getZoneSnapshot(zoneId).orElseThrow();
        assertThat(snapshot.totalPowerGeneration()).isCloseTo(60.0, within(0.001));
        assertThat(snapshot.totalPowerConsumption()).isCloseTo(35.0, within(0.001));
        assertThat(snapshot.onlineNodeCount()).isEqualTo(1);
        assertThat(snapshot.netPowerBalance()).isCloseTo(25.0, within(0.001));
    }

    @Test
    void concurrentTelemetryUpdatesHaveZeroLostUpdates() throws Exception {
        UUID zoneId = zone.getId();
        int meterCount = 64;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(meterCount);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < meterCount; i++) {
                UUID meterId = UUID.randomUUID();
                executor.submit(() -> {
                    try {
                        start.await();
                        UUID session = UUID.randomUUID();
                        for (long seq = 1; seq <= 10; seq++) {
                            aggregationService.recordSmartMeterReading(
                                    zoneId, meterId, seq * 1.0, true, seq, session, Instant.now());
                        }
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            assertThat(done.await(15, TimeUnit.SECONDS)).isTrue();
        }

        ZoneSnapshot snapshot = aggregationService.getZoneSnapshot(zoneId).orElseThrow();
        assertThat(snapshot.totalPowerConsumption()).isCloseTo(meterCount * 10.0, within(0.001));
        assertThat(snapshot.onlineNodeCount()).isEqualTo(meterCount);
    }

    @Test
    void greedyDischargeAllocationPrioritizesHigherSocMatchesSpecExampleAndPreventsDuplicateAllocation() {
        UUID zoneId = zone.getId();
        UUID solarId = UUID.randomUUID();
        UUID meterId = UUID.randomUUID();
        Instant now = Instant.now();

        aggregationService.recordSolarReading(zoneId, solarId, 50.0, true, 1L, UUID.randomUUID(), now);
        aggregationService.recordSmartMeterReading(zoneId, meterId, 120.0, true, 1L, UUID.randomUUID(), now);

        BatteryNode b1 = createConnectedBattery("BAL-B1", 90.0, 30.0, 30.0, true);
        BatteryNode b2 = createConnectedBattery("BAL-B2", 75.0, 25.0, 25.0, true);
        BatteryNode b3 = createConnectedBattery("BAL-B3", 60.0, 20.0, 20.0, true);
        // Offline battery must be excluded
        BatteryNode offline = createConnectedBattery("BAL-OFF", 99.0, 50.0, 50.0, false);

        registerBatteryMetrics(b1, true, true, BatteryState.IDLE, now);
        registerBatteryMetrics(b2, true, true, BatteryState.IDLE, now);
        registerBatteryMetrics(b3, true, true, BatteryState.IDLE, now);
        registerBatteryMetrics(offline, false, true, BatteryState.IDLE, now);

        BalancingResult first = balancingService.evaluateZone(zoneId).orElseThrow();
        assertThat(first.mode()).isEqualTo(BalancingMode.DEFICIT_DISCHARGING);
        assertThat(first.preBatteryBalanceKw()).isCloseTo(-70.0, within(0.001));
        assertThat(first.allocatedPowerKw()).isCloseTo(70.0, within(0.001));
        assertThat(first.remainingDeficitKw()).isCloseTo(0.0, within(0.001));
        assertThat(first.allocations()).hasSize(3);
        assertThat(first.allocations().get(0).deviceId()).isEqualTo(b1.getId());
        assertThat(first.allocations().get(0).targetPowerKw()).isCloseTo(30.0, within(0.001));
        assertThat(first.allocations().get(1).deviceId()).isEqualTo(b2.getId());
        assertThat(first.allocations().get(1).targetPowerKw()).isCloseTo(25.0, within(0.001));
        assertThat(first.allocations().get(2).deviceId()).isEqualTo(b3.getId());
        assertThat(first.allocations().get(2).targetPowerKw()).isCloseTo(15.0, within(0.001));

        // Repeated evaluation with pending commands must NOT double allocate
        BalancingResult second = balancingService.evaluateZone(zoneId).orElseThrow();
        assertThat(second.allocatedPowerKw()).isCloseTo(70.0, within(0.001));
        assertThat(second.allocations()).isEmpty();
        assertThat(second.remainingDeficitKw()).isCloseTo(0.0, within(0.001));
    }

    @Test
    void surplusChargingPrioritizesLowerSocReportsInsufficientCapacityAndHysteresisDeadband() {
        UUID zoneId = zone.getId();
        UUID solarId = UUID.randomUUID();
        UUID meterId = UUID.randomUUID();
        Instant now = Instant.now();

        BatteryNode lowSoc = createConnectedBattery("CHG-LOW", 25.0, 20.0, 20.0, true);
        BatteryNode midSoc = createConnectedBattery("CHG-MID", 55.0, 15.0, 15.0, true);
        registerBatteryMetrics(lowSoc, true, true, BatteryState.IDLE, now);
        registerBatteryMetrics(midSoc, true, true, BatteryState.IDLE, now);

        // Deadband fluctuation: +3 kW surplus (between stopThreshold=2 and activation=5)
        aggregationService.recordSolarReading(zoneId, solarId, 53.0, true, 1L, UUID.randomUUID(), now);
        aggregationService.recordSmartMeterReading(zoneId, meterId, 50.0, true, 1L, UUID.randomUUID(), now);
        BalancingResult deadband = balancingService.evaluateZone(zoneId).orElseThrow();
        assertThat(deadband.mode()).isEqualTo(BalancingMode.DEADBAND_HOLD);
        assertThat(deadband.allocations()).isEmpty();

        // Surplus 50 kW exceeds total battery charge limit (20 + 15 = 35 kW) -> 15 kW remaining surplus
        aggregationService.recordSolarReading(zoneId, solarId, 100.0, true, 2L, UUID.randomUUID(), now.plusSeconds(1));
        BalancingResult surplus = balancingService.evaluateZone(zoneId).orElseThrow();
        assertThat(surplus.mode()).isEqualTo(BalancingMode.SURPLUS_CHARGING);
        assertThat(surplus.allocatedPowerKw()).isCloseTo(35.0, within(0.001));
        assertThat(surplus.remainingSurplusKw()).isCloseTo(15.0, within(0.001));
        assertThat(surplus.allocations().get(0).deviceId()).isEqualTo(lowSoc.getId());
        assertThat(surplus.allocations().get(1).deviceId()).isEqualTo(midSoc.getId());
    }

    @Test
    void balancedGridStopsRunningBatteriesAndReversalRequiresConfirmedIdle() {
        UUID zoneId = zone.getId();
        UUID solarId = UUID.randomUUID();
        UUID meterId = UUID.randomUUID();
        Instant now = Instant.now();

        BatteryNode battery = createConnectedBattery("REV-B1", 50.0, 25.0, 25.0, true);
        battery.setCurrentState(BatteryState.CHARGING);
        battery.setDesiredState(BatteryState.CHARGING);
        battery.setCurrentChargingPower(20.0);
        batteryNodeRepository.save(battery);
        registerBatteryMetrics(battery, true, true, BatteryState.CHARGING, now);
        stateMachineService.syncConfirmedState(battery.getId(), BatteryState.CHARGING, BatteryState.CHARGING);

        // Direct reversal CHARGING -> DISCHARGE_REQUEST must be rejected
        BatteryTransitionResult rejected = stateMachineService.sendEvent(
                battery.getId(), BatteryEvent.DISCHARGE_REQUEST, 10.0, "Attempt direct reversal");
        assertThat(rejected.accepted()).isFalse();
        assertThat(rejected.message()).contains("Unsupported transition");

        // Deficit triggers STOP_REQUEST first (waiting for confirmed IDLE)
        aggregationService.recordSolarReading(zoneId, solarId, 20.0, true, 1L, UUID.randomUUID(), now);
        aggregationService.recordSmartMeterReading(zoneId, meterId, 60.0, true, 1L, UUID.randomUUID(), now);
        BalancingResult reversing = balancingService.evaluateZone(zoneId).orElseThrow();
        assertThat(reversing.allocations()).hasSize(1);
        assertThat(reversing.allocations().get(0).commandType()).isEqualTo(CommandType.STOP);
        assertThat(reversing.mode()).isEqualTo(BalancingMode.WAITING_FOR_REVERSAL_IDLE);

        // Once STOP executes and device confirms IDLE, DISCHARGE is allowed
        commandDispatcher.cancelActiveCommand(battery.getId(), "Simulated STOP completed");
        battery = batteryNodeRepository.findById(battery.getId()).orElseThrow();
        battery.setCurrentState(BatteryState.IDLE);
        battery.setDesiredState(BatteryState.IDLE);
        battery.setCurrentChargingPower(0.0);
        battery = batteryNodeRepository.save(battery);
        registerBatteryMetrics(battery, true, true, BatteryState.IDLE, now.plusSeconds(1));
        stateMachineService.syncConfirmedState(battery.getId(), BatteryState.IDLE, BatteryState.IDLE);

        BalancingResult afterIdle = balancingService.evaluateZone(zoneId).orElseThrow();
        assertThat(afterIdle.mode()).isEqualTo(BalancingMode.DEFICIT_DISCHARGING);
        assertThat(afterIdle.allocations()).hasSize(1);
        assertThat(afterIdle.allocations().get(0).commandType()).isEqualTo(CommandType.DISCHARGE);

        // Confirm DISCHARGING, then balance grid -> stops unnecessary operation
        commandDispatcher.cancelActiveCommand(battery.getId(), "Simulated DISCHARGE completed");
        battery = batteryNodeRepository.findById(battery.getId()).orElseThrow();
        battery.setCurrentState(BatteryState.DISCHARGING);
        battery.setCurrentDischargingPower(25.0);
        battery = batteryNodeRepository.save(battery);
        registerBatteryMetrics(battery, true, true, BatteryState.DISCHARGING, now.plusSeconds(2));
        stateMachineService.syncConfirmedState(battery.getId(), BatteryState.DISCHARGING, BatteryState.DISCHARGING);

        aggregationService.recordSolarReading(zoneId, solarId, 60.0, true, 2L, UUID.randomUUID(), now.plusSeconds(2));
        BalancingResult balanced = balancingService.evaluateZone(zoneId).orElseThrow();
        assertThat(balanced.mode()).isEqualTo(BalancingMode.BALANCED_STOP);
        assertThat(balanced.allocations()).hasSize(1);
        assertThat(balanced.allocations().get(0).commandType()).isEqualTo(CommandType.STOP);
    }

    @Test
    void guardsRejectFullDepletedStaleAndFaultyBatteriesAndAllowSafeRecovery() {
        Instant now = Instant.now();
        UUID id = UUID.randomUUID();
        UUID zId = zone.getId();

        BatteryMetrics full = new BatteryMetrics(
                id, zId, true, true, true, 100.0, 95.0, 20.0, 20.0, 20.0, 95.0, 0.95, 0.0, 0.0, 25.0,
                BatteryState.IDLE, BatteryState.IDLE, now, null);
        assertThat(chargingGuard.evaluate(new BatteryTransitionContext(
                id, BatteryState.IDLE, BatteryEvent.CHARGE_REQUEST, full, 10.0, "test", false, true, now)).allowed())
                .isFalse();

        BatteryMetrics depleted = new BatteryMetrics(
                id, zId, true, true, true, 100.0, 20.0, 20.0, 20.0, 20.0, 95.0, 0.95, 0.0, 0.0, 25.0,
                BatteryState.IDLE, BatteryState.IDLE, now, null);
        assertThat(dischargingGuard.evaluate(new BatteryTransitionContext(
                id, BatteryState.IDLE, BatteryEvent.DISCHARGE_REQUEST, depleted, 10.0, "test", false, true, now)).allowed())
                .isFalse();

        BatteryMetrics stale = new BatteryMetrics(
                id, zId, true, true, true, 100.0, 50.0, 20.0, 20.0, 20.0, 95.0, 0.95, 0.0, 0.0, 25.0,
                BatteryState.IDLE, BatteryState.IDLE, now.minusMillis(properties.getTelemetryMaxAgeMs() + 5000), null);
        assertThat(chargingGuard.evaluate(new BatteryTransitionContext(
                id, BatteryState.IDLE, BatteryEvent.CHARGE_REQUEST, stale, 10.0, "test", false, true, now)).allowed())
                .isFalse();

        BatteryMetrics healthyRecovered = new BatteryMetrics(
                id, zId, true, true, true, 100.0, 50.0, 20.0, 20.0, 20.0, 95.0, 0.95, 0.0, 0.0, 30.0,
                BatteryState.FAULT, BatteryState.IDLE, now, null);
        assertThat(faultRecoveryGuard.evaluate(new BatteryTransitionContext(
                id, BatteryState.FAULT, BatteryEvent.FAULT_CLEARED, healthyRecovered, 0.0, "recovered", false, true, now)).allowed())
                .isTrue();

        BatteryMetrics stillHot = new BatteryMetrics(
                id, zId, true, true, true, 100.0, 50.0, 20.0, 20.0, 20.0, 95.0, 0.95, 0.0, 0.0, 75.0,
                BatteryState.FAULT, BatteryState.IDLE, now, null);
        assertThat(faultRecoveryGuard.evaluate(new BatteryTransitionContext(
                id, BatteryState.FAULT, BatteryEvent.FAULT_CLEARED, stillHot, 0.0, "still hot", false, true, now)).allowed())
                .isFalse();
    }

    @Test
    void powerTargetAdjustmentWorksWithoutUnnecessaryIdleTransition() {
        BatteryNode battery = createConnectedBattery("ADJ-B1", 60.0, 30.0, 30.0, true);
        battery.setCurrentState(BatteryState.DISCHARGING);
        battery.setDesiredState(BatteryState.DISCHARGING);
        battery.setCurrentDischargingPower(10.0);
        batteryNodeRepository.save(battery);
        registerBatteryMetrics(battery, true, true, BatteryState.DISCHARGING, Instant.now());
        stateMachineService.syncConfirmedState(battery.getId(), BatteryState.DISCHARGING, BatteryState.DISCHARGING);

        BatteryTransitionResult adjust = stateMachineService.sendEvent(
                battery.getId(), BatteryEvent.DISCHARGE_REQUEST, 20.0, "Scale up discharge");
        assertThat(adjust.accepted()).isTrue();
        assertThat(adjust.fromState()).isEqualTo(BatteryState.DISCHARGING);
        assertThat(adjust.targetState()).isEqualTo(BatteryState.DISCHARGING);
        assertThat(adjust.commandId()).isNotNull();
    }

    private BatteryNode createConnectedBattery(
            String identifier,
            double storedEnergy,
            double maxChargeKw,
            double maxDischargeKw,
            boolean online) {
        BatteryNodeRegistrationRequest req = new BatteryNodeRegistrationRequest();
        req.setDeviceIdentifier(identifier);
        req.setEnergyCapacity(100.0);
        req.setMaxChargingPower(maxChargeKw);
        req.setMaxDischargingPower(maxDischargeKw);
        req.setMinChargeThreshold(20.0);
        req.setMaxChargeThreshold(95.0);
        req.setChargingEfficiency(0.95);
        req.setLatitude(12.97);
        req.setLongitude(77.59);
        NodeRegistrationResponse reg = batteryNodeRegistration.registerBatteryNode(req);

        BatteryNode node = batteryNodeRepository.findById(UUID.fromString(reg.getDeviceId())).orElseThrow();
        node.setGridZone(zone);
        node.setStoredEnergy(storedEnergy);
        node.setCurrentState(BatteryState.IDLE);
        node.setDesiredState(BatteryState.IDLE);
        node = batteryNodeRepository.save(node);

        if (online) {
            DeviceSession session = new DeviceSession(
                    UUID.randomUUID(),
                    node.getId(),
                    node.getDeviceIdentifier(),
                    DeviceType.BATTERY_NODE,
                    null,
                    new BufferedWriter(new StringWriter()));
            connectionRegistry.registerAuthenticatedSession(session);
        }
        return node;
    }

    private void registerBatteryMetrics(
            BatteryNode node,
            boolean online,
            boolean healthy,
            BatteryState currentState,
            Instant ts) {
        node.setCurrentState(currentState);
        BatteryMetrics metrics = BatteryMetrics.fromEntity(node, zone.getId(), online, healthy, null, ts, properties);
        aggregationService.recordBatteryReading(zone.getId(), metrics, 1L, UUID.randomUUID(), ts);
    }
}
