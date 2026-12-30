package com.gridweaver.backend.statemachine.config;

import java.util.Map;
import java.util.Optional;

import org.springframework.context.annotation.Configuration;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.statemachine.action.BatteryTransitionAction;
import com.gridweaver.backend.statemachine.action.ChargingAction;
import com.gridweaver.backend.statemachine.action.DischargingAction;
import com.gridweaver.backend.statemachine.action.FaultAction;
import com.gridweaver.backend.statemachine.action.StopAction;
import com.gridweaver.backend.statemachine.guard.BatteryTransitionGuard;
import com.gridweaver.backend.statemachine.guard.ChargingGuard;
import com.gridweaver.backend.statemachine.guard.DischargingGuard;
import com.gridweaver.backend.statemachine.guard.FaultRecoveryGuard;

/**
 * Immutable declarative battery state machine configuration.
 *
 * <p>Uses a stateless transition table instead of spring-statemachine because
 * {@code spring-attic/spring-statemachine} is archived on Spring Boot 3.5.x /
 * Spring Framework 6.2.x and has no compatible release for Spring Boot 4.2.0 /
 * Spring Framework 7.
 */
@Configuration
public class BatteryStateMachineConfig {

    private final Map<TransitionKey, TransitionDefinition> transitions;

    public BatteryStateMachineConfig(
            ChargingGuard chargingGuard,
            DischargingGuard dischargingGuard,
            FaultRecoveryGuard faultRecoveryGuard,
            ChargingAction chargingAction,
            DischargingAction dischargingAction,
            StopAction stopAction,
            FaultAction faultAction) {
        this.transitions = Map.ofEntries(
                entry(BatteryState.IDLE, BatteryEvent.CHARGE_REQUEST, BatteryState.CHARGING, chargingGuard, chargingAction),
                entry(BatteryState.IDLE, BatteryEvent.DISCHARGE_REQUEST, BatteryState.DISCHARGING, dischargingGuard, dischargingAction),
                entry(BatteryState.CHARGING, BatteryEvent.STOP_REQUEST, BatteryState.IDLE, null, stopAction),
                entry(BatteryState.CHARGING, BatteryEvent.BATTERY_FULL, BatteryState.IDLE, null, stopAction),
                entry(BatteryState.DISCHARGING, BatteryEvent.STOP_REQUEST, BatteryState.IDLE, null, stopAction),
                entry(BatteryState.DISCHARGING, BatteryEvent.BATTERY_LOW, BatteryState.IDLE, null, stopAction),
                entry(BatteryState.IDLE, BatteryEvent.FAULT_DETECTED, BatteryState.FAULT, null, faultAction),
                entry(BatteryState.CHARGING, BatteryEvent.FAULT_DETECTED, BatteryState.FAULT, null, faultAction),
                entry(BatteryState.DISCHARGING, BatteryEvent.FAULT_DETECTED, BatteryState.FAULT, null, faultAction),
                entry(BatteryState.FAULT, BatteryEvent.FAULT_CLEARED, BatteryState.IDLE, faultRecoveryGuard, stopAction));
    }

    public Optional<TransitionDefinition> findTransition(BatteryState source, BatteryEvent event) {
        if (source == null || event == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(transitions.get(new TransitionKey(source, event)));
    }

    public int getTransitionCount() {
        return transitions.size();
    }

    private static Map.Entry<TransitionKey, TransitionDefinition> entry(
            BatteryState source,
            BatteryEvent event,
            BatteryState target,
            BatteryTransitionGuard guard,
            BatteryTransitionAction action) {
        return Map.entry(
                new TransitionKey(source, event),
                new TransitionDefinition(source, event, target, guard, action));
    }

    public record TransitionKey(BatteryState source, BatteryEvent event) {
    }

    public record TransitionDefinition(
            BatteryState source,
            BatteryEvent event,
            BatteryState target,
            BatteryTransitionGuard guard,
            BatteryTransitionAction action) {
    }
}
