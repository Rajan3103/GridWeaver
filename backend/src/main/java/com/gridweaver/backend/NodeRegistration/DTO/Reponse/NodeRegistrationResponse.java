package com.gridweaver.backend.NodeRegistration.DTO.Reponse;

import com.gridweaver.backend.Entity.GridNode.NodeType;

import lombok.Data;

@Data
public class NodeRegistrationResponse {

    private String deviceId;

    private DeviceType deviceType;

    private String deviceIdentifier;

    private String secret_token;

    private String socketPort;

    private String socketHost;

    public enum DeviceType {
        BATTERY_NODE,
        SOLAR_NODE,
        SMART_METER;

        public NodeType toNodeType() {
            return switch (this) {
                case BATTERY_NODE -> NodeType.BATTERY;
                case SOLAR_NODE -> NodeType.SOLAR;
                case SMART_METER -> NodeType.SMART_METER;
            };
        }

        public static DeviceType fromNodeType(NodeType nodeType) {
            return switch (nodeType) {
                case BATTERY -> BATTERY_NODE;
                case SOLAR -> SOLAR_NODE;
                case SMART_METER -> SMART_METER;
            };
        }
    }
}
