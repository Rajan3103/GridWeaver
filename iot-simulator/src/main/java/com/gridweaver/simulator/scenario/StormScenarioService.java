package com.gridweaver.simulator.scenario;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;

/**
 * Manages GridWeaver simulation scenarios ({@code NORMAL}, {@code STORM}, {@code RECOVERY})
 * aligned with the frontend city zones ({@code A}, {@code B}, {@code C}, {@code D}) and
 * backend telemetry event types.
 */
@Service
public class StormScenarioService {

    public enum ScenarioMode {
        NORMAL,
        STORM,
        RECOVERY
    }

    private final AtomicReference<ScenarioMode> currentMode = new AtomicReference<>(ScenarioMode.NORMAL);
    private final Set<String> affectedZones = ConcurrentHashMap.newKeySet();

    public ScenarioMode getCurrentMode() {
        return currentMode.get();
    }

    /**
     * Activates storm mode for the specified zones (or all zones when empty).
     */
    public void activateStorm(Set<String> zones) {
        affectedZones.clear();
        if (zones != null) {
            zones.stream()
                    .filter(z -> z != null && !z.isBlank())
                    .forEach(affectedZones::add);
        }
        currentMode.set(ScenarioMode.STORM);
    }

    /**
     * Transitions from storm mode into recovery mode.
     */
    public void startRecovery() {
        currentMode.set(ScenarioMode.RECOVERY);
    }

    /**
     * Restores normal operating conditions and clears storm-affected zones.
     */
    public void restoreNormal() {
        affectedZones.clear();
        currentMode.set(ScenarioMode.NORMAL);
    }

    public Set<String> getAffectedZones() {
        return Collections.unmodifiableSet(affectedZones);
    }

    /**
     * Returns true when the given zone is impacted by an active storm.
     */
    public boolean isZoneImpacted(String zoneId) {
        if (currentMode.get() != ScenarioMode.STORM) {
            return false;
        }
        return affectedZones.isEmpty() || affectedZones.contains(zoneId);
    }

    /**
     * Maps internal simulator device types to backend {@code TelemetryEvent.EventType} names.
     */
    public String resolveBackendEventType(String deviceType, boolean faulted) {
        if (faulted) {
            return "FAULT_EVENT";
        }
        return switch (deviceType) {
            case "SOLAR_NODE" -> "SOLAR_READING";
            case "BATTERY_NODE" -> "BATTERY_READING";
            case "SMART_METER" -> "METER_READING";
            default -> "SENSOR_READING";
        };
    }

    /**
     * Returns the event emission multiplier for the active scenario mode.
     * Storm mode increases telemetry volume by 2x to stress-test ingestion.
     */
    public int getVolumeMultiplier() {
        return currentMode.get() == ScenarioMode.STORM ? 2 : 1;
    }
}
