package com.gridweaver.backend.Service;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SmartMeter.LoadControlState;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.Repository.SmartMeterRepository;

@Service
public class SmartMeterCommandService {

    private final SmartMeterRepository smartMeterRepository;
    private final NodeCommandDispatcher commandDispatcher;

    public SmartMeterCommandService(
            SmartMeterRepository smartMeterRepository,
            NodeCommandDispatcher commandDispatcher) {
        this.smartMeterRepository = smartMeterRepository;
        this.commandDispatcher = commandDispatcher;
    }

    public ControlCommandResponse shedLoad(UUID deviceId, String reason) {
        return sendCommand(deviceId, CommandType.SHED_LOAD, 0.0, reason);
    }

    public ControlCommandResponse limitLoad(UUID deviceId, double maxPowerKw, String reason) {
        return sendCommand(deviceId, CommandType.LIMIT_LOAD, maxPowerKw, reason);
    }

    public ControlCommandResponse restoreLoad(UUID deviceId, String reason) {
        return sendCommand(deviceId, CommandType.RESTORE_LOAD, null, reason);
    }

    public ControlCommandResponse sendCommand(
            UUID deviceId,
            CommandType commandType,
            Double targetPower,
            String reason) {
        if (commandType == null) {
            throw new IllegalArgumentException("commandType is required");
        }

        SmartMeter meter = smartMeterRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Smart meter not found: " + deviceId));

        if (!meter.isEnabled()) {
            throw new IllegalStateException("Smart meter is disabled: " + deviceId);
        }

        double maxLoad = meter.getMaxLoad() != null ? meter.getMaxLoad() : Double.MAX_VALUE;
        LoadControlState controlState;
        double resolvedPower;

        switch (commandType) {
            case SHED_LOAD, STOP -> {
                resolvedPower = 0.0;
                controlState = LoadControlState.SHED;
            }
            case LIMIT_LOAD -> {
                if (targetPower == null || targetPower <= 0.0 || targetPower > maxLoad) {
                    throw new IllegalArgumentException(
                            "targetPower must be > 0 and <= maxLoad (" + maxLoad + ")");
                }
                resolvedPower = targetPower;
                controlState = LoadControlState.LIMITED;
            }
            case RESTORE_LOAD -> {
                resolvedPower = (targetPower == null) ? maxLoad : targetPower;
                if (resolvedPower <= 0.0 || resolvedPower > maxLoad) {
                    throw new IllegalArgumentException(
                            "targetPower must be > 0 and <= maxLoad (" + maxLoad + ")");
                }
                controlState = LoadControlState.NORMAL;
            }
            default -> throw new IllegalArgumentException("Unsupported commandType for SMART_METER: " + commandType);
        }

        meter.setLoadLimitKw(resolvedPower);
        meter.setLoadControlState(controlState);

        return commandDispatcher.dispatch(
                meter,
                DeviceType.SMART_METER,
                commandType,
                BigDecimal.valueOf(resolvedPower),
                controlState.name(),
                reason);
    }
}
