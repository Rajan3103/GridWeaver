package com.gridweaver.backend.Entity;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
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
public class TelemetryEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Setter(AccessLevel.NONE)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grid_node_id", nullable = false)
    private GridNode gridNode;

    private Long sequenceNumber;

    @Enumerated(EnumType.STRING)
    private EventType eventType;

    // distinguishes sequence number across sessions
    private UUID sessionId;

    @Column(columnDefinition = "json")
    private String payload;

    private Instant deviceTimestamp;

    @CreationTimestamp
    @Setter(AccessLevel.NONE)
    private Instant receivedAt;

    public enum EventType {
        SOLAR_READING,
        BATTERY_READING,
        METER_READING,
        FAULT_EVENT
    }
}
