package com.gridweaver.backend.Service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.DeviceHandling.DTO.CommandAck;
import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.DeviceHandling.DeviceSession;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Service.NodeCommandDispatcher.ActiveCommandSnapshot;

@Service
public class DeviceCommandService {

    private final BatteryCommandService batteryCommandService;
    private final NodeCommandDispatcher commandDispatcher;
    private final ConnectionRegistry connectionRegistry;

    public DeviceCommandService(
            BatteryCommandService batteryCommandService,
            NodeCommandDispatcher commandDispatcher,
            ConnectionRegistry connectionRegistry) {
        this.batteryCommandService = batteryCommandService;
        this.commandDispatcher = commandDispatcher;
        this.connectionRegistry = connectionRegistry;
    }

    public ControlCommandResponse sendChargeCommand(UUID batteryId, double targetPowerKw, String reason) {
        return batteryCommandService.charge(batteryId, targetPowerKw, reason);
    }

    public ControlCommandResponse sendDischargeCommand(UUID batteryId, double targetPowerKw, String reason) {
        return batteryCommandService.discharge(batteryId, targetPowerKw, reason);
    }

    public ControlCommandResponse sendStopCommand(UUID batteryId, String reason) {
        return batteryCommandService.stop(batteryId, reason);
    }

    public ControlCommandResponse sendBatteryCommand(
            UUID batteryId,
            CommandType commandType,
            Double targetPowerKw,
            String reason) {
        return batteryCommandService.sendCommand(batteryId, commandType, targetPowerKw, reason);
    }

    public ControlCommandResponse sendBatteryCommandAllowingFaultStop(UUID batteryId, String reason) {
        return batteryCommandService.sendStopAllowingFault(batteryId, reason);
    }

    public boolean cancelActiveCommand(UUID deviceId, String reason) {
        return commandDispatcher.cancelActiveCommand(deviceId, reason);
    }

    public boolean hasActiveCommand(UUID deviceId) {
        return commandDispatcher.hasActiveCommand(deviceId);
    }

    public Optional<ActiveCommandSnapshot> getActiveCommand(UUID deviceId) {
        return commandDispatcher.getActiveCommand(deviceId);
    }

    public boolean isDeviceConnected(UUID deviceId) {
        return connectionRegistry.getSessionByDeviceId(deviceId)
                .filter(DeviceSession::isAuthenticated)
                .isPresent();
    }

    public void handleCommandAck(CommandAck ack, DeviceSession session) {
        commandDispatcher.handleCommandAck(ack, session);
    }
}
