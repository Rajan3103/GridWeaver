package com.gridweaver.backend.NodeRegistration.DTO.Reponse;

import lombok.Data;

@Data
public class NodeRegistrationResponse {

    private String deviceId;

    private DeviceType deviceType;

    private String deviceIdentifier;

    private String secret_token;

    private String socketPort;

    private String socketHost;

    public enum DeviceType{
        BATTERY_NODE,
        SOLAR_NODE,
        SMART_METER
    }

}
