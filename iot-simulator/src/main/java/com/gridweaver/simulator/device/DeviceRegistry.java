package com.gridweaver.simulator.device;

import com.gridweaver.simulator.device.VirtualDevice.DeviceStatus;
import com.gridweaver.simulator.device.VirtualDevice.DeviceType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Creates and manages the configured fleet of virtual GridWeaver IoT devices.
 */
@Component
public class DeviceRegistry {

    private static final double BASE_LATITUDE = 12.9716;
    private static final double BASE_LONGITUDE = 77.5946;

    private final List<VirtualDevice> devices;

    public DeviceRegistry(@Value("${gridweaver.simulator.device-count:5}") int deviceCount) {
        if (deviceCount <= 0) {
            throw new IllegalArgumentException("deviceCount must be greater than 0");
        }
        this.devices = Collections.unmodifiableList(initializeDevices(deviceCount));
    }

    private static List<VirtualDevice> initializeDevices(int deviceCount) {
        DeviceType[] types = DeviceType.values();
        List<VirtualDevice> list = new ArrayList<>(deviceCount);

        for (int i = 1; i <= deviceCount; i++) {
            String deviceId = String.format("device-%03d", i);
            DeviceType type = types[(i - 1) % types.length];
            String zoneId = String.format("zone-%02d", ((i - 1) % 3) + 1);
            double latitude = BASE_LATITUDE + (i * 0.005);
            double longitude = BASE_LONGITUDE + (i * 0.005);
            list.add(new VirtualDevice(deviceId, type, zoneId, latitude, longitude, DeviceStatus.ACTIVE));
        }
        return list;
    }

    public List<VirtualDevice> getAllDevices() {
        return devices;
    }

    public Optional<VirtualDevice> findById(String deviceId) {
        return devices.stream()
                .filter(device -> device.getDeviceId().equals(deviceId))
                .findFirst();
    }
}
