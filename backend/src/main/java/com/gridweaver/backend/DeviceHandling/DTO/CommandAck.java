package com.gridweaver.backend.DeviceHandling.DTO;

import java.time.Instant;
import java.util.UUID;

import lombok.Data;

@Data
public class CommandAck {

    private UUID commandId;

    private UUID deviceId;

    private boolean accepted;

    private String reason;

    private Instant timestamp;
}
