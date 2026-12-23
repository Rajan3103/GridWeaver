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

    private final List<VirtualDevice> devices;

    public DeviceRegistry(@Value("${gridweaver.simulator.device-count:5}") int deviceCount) {
        if (deviceCount <= 0) {
            throw new IllegalArgumentException("deviceCount must be greater than 0");
        }
        this.devices = Collections.unmodifiableList(initializeDevices(deviceCount));
    }

    private static List<VirtualDevice> initializeDevices(int deviceCount) {
        DeviceType[] types = DeviceType.values();
        CityZone[] zones = CityZone.values();
        List<VirtualDevice> list = new ArrayList<>(deviceCount);

        for (int i = 1; i <= deviceCount; i++) {
            String deviceId = String.format("device-%03d", i);
            DeviceType type = types[(i - 1) % types.length];
            CityZone zone = zones[(i - 1) % zones.length];
            double[] coords = zone.coordinateForIndex((i - 1) / zones.length);
            list.add(new VirtualDevice(deviceId, type, zone.name(), coords[0], coords[1], DeviceStatus.ACTIVE));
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
