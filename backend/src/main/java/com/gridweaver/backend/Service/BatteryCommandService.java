package com.gridweaver.backend.Service;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.Repository.BatteryNodeRepository;

@Service
public class BatteryCommandService {

    private final BatteryNodeRepository batteryNodeRepository;
    private final NodeCommandDispatcher commandDispatcher;

    public BatteryCommandService(
            BatteryNodeRepository batteryNodeRepository,
            NodeCommandDispatcher commandDispatcher) {
        this.batteryNodeRepository = batteryNodeRepository;
        this.commandDispatcher = commandDispatcher;
    }

    public ControlCommandResponse charge(UUID deviceId, double targetPower, String reason) {
        return sendCommand(deviceId, CommandType.CHARGE, targetPower, reason);
    }

    public ControlCommandResponse discharge(UUID deviceId, double targetPower, String reason) {
        return sendCommand(deviceId, CommandType.DISCHARGE, targetPower, reason);
    }

    public ControlCommandResponse stop(UUID deviceId, String reason) {
        return sendCommand(deviceId, CommandType.STOP, 0.0, reason);
    }

    public ControlCommandResponse sendStopAllowingFault(UUID deviceId, String reason) {
        BatteryNode battery = batteryNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Battery node not found: " + deviceId));
        if (!battery.isEnabled()) {
            throw new IllegalStateException("Battery node is disabled: " + deviceId);
        }
        battery.setDesiredState(BatteryState.IDLE);
        return commandDispatcher.dispatch(
                battery,
                DeviceType.BATTERY_NODE,
                CommandType.STOP,
                BigDecimal.ZERO,
                BatteryState.IDLE.name(),
                reason);
    }

    public ControlCommandResponse sendCommand(
            UUID deviceId,
            CommandType commandType,
            Double targetPower,
            String reason) {
        if (commandType == null) {
            throw new IllegalArgumentException("commandType is required");
        }

        BatteryNode battery = batteryNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Battery node not found: " + deviceId));

        if (!battery.isEnabled()) {
            throw new IllegalStateException("Battery node is disabled: " + deviceId);
        }
        if (battery.getCurrentState() == BatteryState.FAULT) {
            throw new IllegalStateException("Cannot command battery node in FAULT state: " + deviceId);
        }

        BatteryState desiredState;
        double resolvedPower;

        switch (commandType) {
            case CHARGE -> {
                resolvedPower = requirePositiveTargetPower(targetPower, battery.getMaxChargingPower(), "maxChargingPower");
                if (battery.getStoredEnergy() != null && battery.getMaxChargeThreshold() != null
                        && battery.getStoredEnergy() >= battery.getMaxChargeThreshold()) {
                    throw new IllegalStateException("Battery is already at or above maxChargeThreshold");
                }
                desiredState = BatteryState.CHARGING;
            }
            case DISCHARGE -> {
                resolvedPower = requirePositiveTargetPower(targetPower, battery.getMaxDischargingPower(), "maxDischargingPower");
                if (battery.getStoredEnergy() != null && battery.getMinChargeThreshold() != null
                        && battery.getStoredEnergy() <= battery.getMinChargeThreshold()) {
                    throw new IllegalStateException("Battery is already at or below minChargeThreshold");
                }
                desiredState = BatteryState.DISCHARGING;
            }
            case STOP -> {
                resolvedPower = 0.0;
                desiredState = BatteryState.IDLE;
            }
            default -> throw new IllegalArgumentException("Unsupported commandType for BATTERY_NODE: " + commandType);
        }

        battery.setDesiredState(desiredState);

        return commandDispatcher.dispatch(
                battery,
                DeviceType.BATTERY_NODE,
                commandType,
                BigDecimal.valueOf(resolvedPower),
                desiredState.name(),
                reason);
    }

    private static double requirePositiveTargetPower(Double targetPower, Double maxAllowed, String limitName) {
        if (targetPower == null || targetPower <= 0.0) {
            throw new IllegalArgumentException("targetPower must be > 0");
        }
        if (maxAllowed != null && targetPower > maxAllowed) {
            throw new IllegalArgumentException("targetPower exceeds " + limitName + " (" + maxAllowed + ")");
        }
        return targetPower;
    }
}
