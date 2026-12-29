package com.gridweaver.backend.statemachine.action;

import java.util.UUID;

import com.gridweaver.backend.model.BatteryTransitionContext;

@FunctionalInterface
public interface BatteryTransitionAction {

    ActionResult execute(BatteryTransitionContext context);

    record ActionResult(boolean succeeded, UUID commandId, String message) {
        public static ActionResult ok(UUID commandId, String message) {
            return new ActionResult(true, commandId, message);
        }

        public static ActionResult fail(String message) {
            return new ActionResult(false, null, message);
        }
    }
}
