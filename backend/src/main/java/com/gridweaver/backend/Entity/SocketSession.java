package com.gridweaver.backend.Entity;

import java.util.UUID;

import jakarta.persistence.Entity;
import lombok.Data;

@Entity
@Data
public class SocketSession {
private UUID deviceId;

private String deviceIdentifier;

private boolean authenticated;
}
