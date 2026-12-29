package com.gridweaver.backend.statemachine.guard;

import com.gridweaver.backend.model.BatteryTransitionContext;

@FunctionalInterface
public interface BatteryTransitionGuard {

    GuardDecision evaluate(BatteryTransitionContext context);

    record GuardDecision(boolean allowed, String reason) {
        public static GuardDecision allow() {
            return new GuardDecision(true, null);
        }

        public static GuardDecision deny(String reason) {
            return new GuardDecision(false, reason);
        }
    }
}
