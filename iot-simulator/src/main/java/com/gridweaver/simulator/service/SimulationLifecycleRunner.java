package com.gridweaver.simulator.service;

import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Optionally auto-starts {@link SimulationRunnerService} when the application boots,
 * controlled by {@code gridweaver.simulator.auto-start}.
 */
@Component
public class SimulationLifecycleRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SimulationLifecycleRunner.class);

    private final SimulationRunnerService simulationRunnerService;
    private final boolean autoStart;

    public SimulationLifecycleRunner(
            SimulationRunnerService simulationRunnerService,
            @Value("${gridweaver.simulator.auto-start:false}") boolean autoStart) {
        this.simulationRunnerService = Objects.requireNonNull(
                simulationRunnerService, "simulationRunnerService must not be null");
        this.autoStart = autoStart;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (autoStart) {
            log.info("Auto-starting GridWeaver IoT simulation runner");
            simulationRunnerService.start();
        } else {
            log.info("GridWeaver IoT simulation runner auto-start is disabled");
        }
    }

    public boolean isAutoStartEnabled() {
        return autoStart;
    }
}
