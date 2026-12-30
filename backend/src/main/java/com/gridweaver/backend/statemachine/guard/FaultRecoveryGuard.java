package com.gridweaver.backend.statemachine.guard;

import org.springframework.stereotype.Component;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.model.BatteryMetrics;
import com.gridweaver.backend.model.BatteryTransitionContext;

@Component
public class FaultRecoveryGuard implements BatteryTransitionGuard {

    private final GridBalancingProperties properties;

    public FaultRecoveryGuard(GridBalancingProperties properties) {
        this.properties = properties;
    }

    @Override
    public GuardDecision evaluate(BatteryTransitionContext context) {
        BatteryMetrics metrics = context.metrics();
        if (metrics == null) {
            return GuardDecision.deny("Battery metrics unavailable");
        }
        if (context.currentState() != BatteryState.FAULT) {
            return GuardDecision.deny("Battery is not in FAULT state");
        }
        if (!metrics.enabled()) {
            return GuardDecision.deny("Battery is disabled");
        }
        if (!metrics.online() || !context.deviceAuthenticated()) {
            return GuardDecision.deny("Battery is not connected and authenticated");
        }
        if (!metrics.healthy()) {
            return GuardDecision.deny("Fault condition has not cleared");
        }
        if (!metrics.isTelemetryFresh(context.evaluatedAt(), properties.getTelemetryMaxAgeMs())) {
            return GuardDecision.deny("Battery telemetry is stale");
        }
        if (!metrics.hasValidCapacity() || metrics.storedEnergyKwh() < 0.0
                || metrics.storedEnergyKwh() > metrics.energyCapacityKwh()) {
            return GuardDecision.deny("Battery energy measurements are invalid");
        }
        if (metrics.temperatureC() != null && metrics.temperatureC() > properties.getMaxBatteryTemperatureC()) {
            return GuardDecision.deny("Battery temperature exceeds safe operating limit");
        }
        if (context.hasConflictingPendingCommand()) {
            return GuardDecision.deny("Conflicting command is already pending");
        }
        return GuardDecision.allow();
    }
}
