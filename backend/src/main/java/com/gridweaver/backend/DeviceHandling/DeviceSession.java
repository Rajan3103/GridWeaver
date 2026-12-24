package com.gridweaver.backend.DeviceHandling;

import java.time.LocalDateTime;
import java.util.UUID;

import com.gridweaver.backend.Entity.GridNode.NodeType;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;

import lombok.Data;
@Data
public class DeviceSession {
    private UUID deviceId;

    private String deviceIdentifier;

    private DeviceType deviceType;

    private String secretToken;

    private LocalDateTime createdAt;
}
