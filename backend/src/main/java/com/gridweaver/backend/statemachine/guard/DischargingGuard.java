package com.gridweaver.backend.statemachine.guard;

import org.springframework.stereotype.Component;

import com.gridweaver.backend.Config.GridBalancingProperties;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.model.BatteryMetrics;
import com.gridweaver.backend.model.BatteryTransitionContext;

@Component
public class DischargingGuard implements BatteryTransitionGuard {

    private final GridBalancingProperties properties;

    public DischargingGuard(GridBalancingProperties properties) {
        this.properties = properties;
    }

    @Override
    public GuardDecision evaluate(BatteryTransitionContext context) {
        BatteryMetrics metrics = context.metrics();
        if (metrics == null) {
            return GuardDecision.deny("Battery metrics unavailable");
        }
        if (!metrics.online() || !context.deviceAuthenticated()) {
            return GuardDecision.deny("Battery is not connected and authenticated");
        }
        if (!metrics.enabled()) {
            return GuardDecision.deny("Battery is disabled");
        }
        if (!metrics.healthy() || metrics.currentState() == BatteryState.FAULT) {
            return GuardDecision.deny("Battery is not healthy");
        }
        if (!metrics.isTelemetryFresh(context.evaluatedAt(), properties.getTelemetryMaxAgeMs())) {
            return GuardDecision.deny("Battery telemetry is stale");
        }
        if (!metrics.hasValidCapacity()) {
            return GuardDecision.deny("Battery energyCapacity must be positive");
        }
        if (metrics.isBelowOrAtMinThreshold()) {
            return GuardDecision.deny("Battery storedEnergy is at or below minChargeThreshold");
        }
        double requestedPower = context.requestedPowerKw();
        if (requestedPower <= 0.0 || requestedPower > metrics.maxDischargingPowerKw()) {
            return GuardDecision.deny("Requested discharging power must be > 0 and <= maxDischargingPower");
        }
        if (context.hasConflictingPendingCommand()) {
            return GuardDecision.deny("Conflicting command is already pending");
        }
        return GuardDecision.allow();
    }
}
