package com.gridweaver.backend.Entity;

import java.util.UUID;

import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;

import jakarta.persistence.Entity;
import lombok.Data;

@Entity
@Data
public class SocketSession {
private UUID deviceId;

private String deviceIdentifier;

private DeviceType deviceType;

private boolean authenticated;
}
