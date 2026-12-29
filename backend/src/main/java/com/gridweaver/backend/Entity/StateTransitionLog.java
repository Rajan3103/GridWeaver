package com.gridweaver.backend.Entity;

import java.time.Instant;
import java.util.UUID;

import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.enums.BatteryEvent;
import com.gridweaver.backend.enums.TransitionOutcome;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class StateTransitionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Setter(AccessLevel.NONE)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "battery_node_id", nullable = false)
    private BatteryNode batteryNode;

    @Enumerated(EnumType.STRING)
    private BatteryState batteryState;

    @Enumerated(EnumType.STRING)
    private BatteryState newState;

    @Enumerated(EnumType.STRING)
    private BatteryEvent triggerEvent;

    @Enumerated(EnumType.STRING)
    private TransitionOutcome outcome;

    private String reason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "control_command_id")
    private ControlCommand controlCommand;

    private Instant timestamp;
}
