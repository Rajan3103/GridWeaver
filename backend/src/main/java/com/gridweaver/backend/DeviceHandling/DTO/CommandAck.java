package com.gridweaver.backend.DeviceHandling.DTO;

import java.time.Instant;
import java.util.UUID;

import lombok.Data;

@Data
public class CommandAck {

    private UUID commandId;

    private UUID deviceId;

    private Boolean accepted;

    private String status;

    private String reason;

    private Instant timestamp;

    public boolean isAccepted() {
        if (accepted != null) {
            return accepted;
        }
        if (status == null || status.isBlank()) {
            return false;
        }
        String normalized = status.trim().toUpperCase();
        return "EXECUTED".equals(normalized)
                || "ACKNOWLEDGED".equals(normalized)
                || "ACCEPTED".equals(normalized)
                || "OK".equals(normalized);
    }
}
