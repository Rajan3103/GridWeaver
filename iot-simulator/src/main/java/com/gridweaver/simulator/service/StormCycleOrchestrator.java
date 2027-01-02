package com.gridweaver.simulator.service;

import com.gridweaver.simulator.scenario.StormDisruptionEngine;
import com.gridweaver.simulator.scenario.StormScenarioService;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Coordinates end-to-end storm activation, device fault injection, telemetry publishing,
 * and recovery transitions back to normal operation.
 */
@Service
public class StormCycleOrchestrator {

    private final StormScenarioService stormScenarioService;
    private final StormDisruptionEngine disruptionEngine;
    private final SimulationRunnerService simulationRunnerService;

    public StormCycleOrchestrator(
            StormScenarioService stormScenarioService,
            StormDisruptionEngine disruptionEngine,
            SimulationRunnerService simulationRunnerService) {
        this.stormScenarioService = Objects.requireNonNull(
                stormScenarioService, "stormScenarioService must not be null");
        this.disruptionEngine = Objects.requireNonNull(
                disruptionEngine, "disruptionEngine must not be null");
        this.simulationRunnerService = Objects.requireNonNull(
                simulationRunnerService, "simulationRunnerService must not be null");
    }

    /**
     * Activates storm mode for {@code zones}, faults up to {@code maxFaults} active devices,
     * and publishes a storm telemetry cycle.
     *
     * @return list of device IDs faulted during storm activation
     */
    public List<String> triggerStorm(Set<String> zones, int maxFaults) {
        stormScenarioService.activateStorm(zones);
        List<String> faultedIds = disruptionEngine.applyStormDisruptions(maxFaults);
        simulationRunnerService.runCycle();
        return faultedIds;
    }

    /**
     * Transitions into recovery mode, restores all faulted devices, publishes recovery events,
     * and returns the simulator to normal operation.
     *
     * @return list of device IDs restored to active status
     */
    public List<String> recoverAndRestore() {
        stormScenarioService.startRecovery();
        List<String> recoveredIds = disruptionEngine.recoverFaultedDevices();
        simulationRunnerService.runCycle();
        stormScenarioService.restoreNormal();
        return recoveredIds;
    }
}
