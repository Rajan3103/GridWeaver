package com.gridweaver.backend.Entity;

import java.time.Instant;
import java.util.UUID;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;

import jakarta.persistence.Entity;

@Entity
public class StateTransitionLog {
private UUID id;

private BatteryNode batteryNode;

private BatteryState batteryState;

private BatteryState newState;

private String reason;

private ControlCommand controlCommand;

private Instant timestamp;
}
