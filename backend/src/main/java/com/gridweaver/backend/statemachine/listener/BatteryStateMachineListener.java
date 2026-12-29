package com.gridweaver.backend.statemachine.listener;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Service.ControlCommandPersistenceService;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.enums.TransitionOutcome;

@Component
public class BatteryStateMachineListener {

    private static final Logger log = LoggerFactory.getLogger(BatteryStateMachineListener.class);

    private final ControlCommandPersistenceService persistenceService;

    public BatteryStateMachineListener(ControlCommandPersistenceService persistenceService) {
        this.persistenceService = persistenceService;
    }

    public void onTransitionRequested(
            UUID deviceId,
            BatteryState fromState,
            BatteryState targetState,
            BatteryEvent event,
            UUID commandId,
            String reason) {
        TransitionOutcome outcome = targetState == BatteryState.FAULT
                ? TransitionOutcome.FAULT
                : (event == BatteryEvent.FAULT_CLEARED ? TransitionOutcome.RECOVERY : TransitionOutcome.REQUESTED);
        log.info("Battery {} transition {}: {} --({})--> {} (cmd={}) reason={}",
                deviceId, outcome, fromState, event, targetState, commandId, reason);
        persistenceService.recordBatteryStateTransition(
                deviceId, fromState, targetState, event, outcome, reason, commandId, Instant.now());
    }

    public void onTransitionRejected(
            UUID deviceId,
            BatteryState currentState,
            BatteryEvent event,
            String reason) {
        log.warn("Battery {} transition REJECTED: {} on {} reason={}", deviceId, event, currentState, reason);
        persistenceService.recordBatteryStateTransition(
                deviceId, currentState, currentState, event, TransitionOutcome.REJECTED, reason, null, Instant.now());
    }
}
