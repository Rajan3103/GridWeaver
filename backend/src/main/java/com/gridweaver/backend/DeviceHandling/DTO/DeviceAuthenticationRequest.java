package com.gridweaver.backend.DeviceHandling.DTO;

import java.util.UUID;

import lombok.Data;

@Data

public class DeviceAuthenticationRequest {
    private UUID deviceId;

    private String deviceIdentifier;

    private String secretToken;
}
