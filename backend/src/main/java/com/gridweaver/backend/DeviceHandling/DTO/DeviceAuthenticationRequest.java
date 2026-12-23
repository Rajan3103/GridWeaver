package com.gridweaver.backend.DeviceHandling.DTO;

import java.util.UUID;

import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;

import lombok.Data;

@Data

public class DeviceAuthenticationRequest {
    private UUID deviceId;

    private String deviceIdentifier;

    private DeviceType deviceType;

    private String secretToken;
}
