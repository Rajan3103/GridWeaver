package com.gridweaver.simulator.scenario;

import com.gridweaver.simulator.device.DeviceRegistry;
import com.gridweaver.simulator.device.VirtualDevice;
import com.gridweaver.simulator.device.VirtualDevice.DeviceStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Applies storm-induced device disruptions to impacted zones and restores devices during recovery.
 */
@Component
public class StormDisruptionEngine {

    private static final Logger log = LoggerFactory.getLogger(StormDisruptionEngine.class);

    private final DeviceRegistry deviceRegistry;
    private final StormScenarioService stormScenarioService;

    public StormDisruptionEngine(DeviceRegistry deviceRegistry, StormScenarioService stormScenarioService) {
        this.deviceRegistry = Objects.requireNonNull(deviceRegistry, "deviceRegistry must not be null");
        this.stormScenarioService = Objects.requireNonNull(stormScenarioService, "stormScenarioService must not be null");
    }

    /**
     * Marks up to {@code maxFaults} active devices in storm-impacted zones as {@link DeviceStatus#FAULT}.
     * Does nothing unless the current scenario is {@link StormScenarioService.ScenarioMode#STORM}.
     *
     * @return list of device IDs transitioned to {@code FAULT}
     */
    public List<String> applyStormDisruptions(int maxFaults) {
        if (maxFaults <= 0 || stormScenarioService.getCurrentMode() != StormScenarioService.ScenarioMode.STORM) {
            return Collections.emptyList();
        }

        List<String> faultedIds = new ArrayList<>();
        for (VirtualDevice device : deviceRegistry.getAllDevices()) {
            if (faultedIds.size() >= maxFaults) {
                break;
            }
            if (device.getStatus() == DeviceStatus.ACTIVE
                    && stormScenarioService.isZoneImpacted(device.getZoneId())) {
                device.setStatus(DeviceStatus.FAULT);
                faultedIds.add(device.getDeviceId());
            }
        }
        if (!faultedIds.isEmpty()) {
            log.warn("Storm disruption faulted {} device(s): {}", faultedIds.size(), faultedIds);
        }
        return Collections.unmodifiableList(faultedIds);
    }

    /**
     * Restores all {@link DeviceStatus#FAULT} devices back to {@link DeviceStatus#ACTIVE}.
     *
     * @return list of recovered device IDs
     */
    public List<String> recoverFaultedDevices() {
        List<String> recoveredIds = new ArrayList<>();
        for (VirtualDevice device : deviceRegistry.getAllDevices()) {
            if (device.getStatus() == DeviceStatus.FAULT) {
                device.setStatus(DeviceStatus.ACTIVE);
                recoveredIds.add(device.getDeviceId());
            }
        }
        if (!recoveredIds.isEmpty()) {
            log.info("Recovered {} faulted device(s): {}", recoveredIds.size(), recoveredIds);
        }
        return Collections.unmodifiableList(recoveredIds);
    }
}
