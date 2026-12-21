package com.gridweaver.simulator.device;

import java.util.Objects;

/**
 * Represents a simulated GridWeaver IoT device with identity, location, and operational status.
 */
public class VirtualDevice {

    public enum DeviceType {
        SOLAR_NODE,
        BATTERY_NODE,
        SMART_METER
    }

    public enum DeviceStatus {
        ACTIVE,
        INACTIVE,
        FAULT
    }

    private final String deviceId;
    private final DeviceType deviceType;
    private final String zoneId;
    private final double latitude;
    private final double longitude;
    private volatile DeviceStatus status;

    public VirtualDevice(
            String deviceId,
            DeviceType deviceType,
            String zoneId,
            double latitude,
            double longitude,
            DeviceStatus status) {
        if (deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("deviceId must not be blank");
        }
        if (zoneId == null || zoneId.isBlank()) {
            throw new IllegalArgumentException("zoneId must not be blank");
        }
        this.deviceId = deviceId;
        this.deviceType = Objects.requireNonNull(deviceType, "deviceType must not be null");
        this.zoneId = zoneId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.status = Objects.requireNonNull(status, "status must not be null");
    }

    public String getDeviceId() {
        return deviceId;
    }

    public DeviceType getDeviceType() {
        return deviceType;
    }

    public String getZoneId() {
        return zoneId;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public DeviceStatus getStatus() {
        return status;
    }

    public void setStatus(DeviceStatus status) {
        this.status = Objects.requireNonNull(status, "status must not be null");
    }
}
