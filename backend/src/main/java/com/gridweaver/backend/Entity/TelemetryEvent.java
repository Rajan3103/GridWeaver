package com.gridweaver.backend.Entity;

import java.time.Instant;
import java.util.UUID;

import org.springframework.boot.jackson.autoconfigure.JacksonProperties.Json;

import jakarta.persistence.Entity;

@Entity
public class TelemetryEvent {
private UUID id;

private GridNode gridNode;

private Long sequenceNumber;

private EventType eventType;

//distinguishes sequence number across devices
private UUID sessionId;

private Json payload;

private Instant deviceTimeStamp;

private Instant RecievedAt;

private enum EventType{
    SOLAR_READING,
    BATTERY_READING,
    METER_READING,
    FAULT_EVENT
}
}
