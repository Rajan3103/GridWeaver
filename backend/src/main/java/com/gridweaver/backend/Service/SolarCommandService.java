package com.gridweaver.backend.Service;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.Entity.ControlCommand.CommandType;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.Repository.SolarNodeRepository;

@Service
public class SolarCommandService {

    private final SolarNodeRepository solarNodeRepository;
    private final NodeCommandDispatcher commandDispatcher;

    public SolarCommandService(
            SolarNodeRepository solarNodeRepository,
            NodeCommandDispatcher commandDispatcher) {
        this.solarNodeRepository = solarNodeRepository;
        this.commandDispatcher = commandDispatcher;
    }

    public ControlCommandResponse curtailGeneration(UUID deviceId, double targetPowerKw, String reason) {
        return sendCommand(deviceId, CommandType.CURTAIL_GENERATION, targetPowerKw, reason);
    }

    public ControlCommandResponse stop(UUID deviceId, String reason) {
        return sendCommand(deviceId, CommandType.STOP, 0.0, reason);
    }

    public ControlCommandResponse resumeGeneration(UUID deviceId, String reason) {
        return sendCommand(deviceId, CommandType.RESUME_GENERATION, null, reason);
    }

    public ControlCommandResponse sendCommand(
            UUID deviceId,
            CommandType commandType,
            Double targetPower,
            String reason) {
        if (commandType == null) {
            throw new IllegalArgumentException("commandType is required");
        }

        SolarNode solar = solarNodeRepository.findById(deviceId)
                .orElseThrow(() -> new DeviceNotFountException("Solar node not found: " + deviceId));

        if (!solar.isEnabled()) {
            throw new IllegalStateException("Solar node is disabled: " + deviceId);
        }
        if (solar.getOperationalStatus() == OperationalStatus.FAULT) {
            throw new IllegalStateException("Cannot command solar node in FAULT state: " + deviceId);
        }

        double ratedPower = solar.getRatedPower() != null ? solar.getRatedPower() : Double.MAX_VALUE;
        OperationalStatus desiredStatus;
        double resolvedPower;

        switch (commandType) {
            case CURTAIL_GENERATION -> {
                if (targetPower == null || targetPower < 0.0 || targetPower > ratedPower) {
                    throw new IllegalArgumentException(
                            "targetPower must be between 0 and ratedPower (" + ratedPower + ")");
                }
                resolvedPower = targetPower;
                desiredStatus = (resolvedPower == 0.0) ? OperationalStatus.INACTIVE : OperationalStatus.ACTIVE;
            }
            case STOP -> {
                resolvedPower = 0.0;
                desiredStatus = OperationalStatus.INACTIVE;
            }
            case RESUME_GENERATION -> {
                resolvedPower = (targetPower == null) ? ratedPower : targetPower;
                if (resolvedPower <= 0.0 || resolvedPower > ratedPower) {
                    throw new IllegalArgumentException(
                            "targetPower must be > 0 and <= ratedPower (" + ratedPower + ")");
                }
                desiredStatus = OperationalStatus.ACTIVE;
            }
            default -> throw new IllegalArgumentException("Unsupported commandType for SOLAR_NODE: " + commandType);
        }

        solar.setDesiredStatus(desiredStatus);
        solar.setTargetPowerLimit(resolvedPower);

        return commandDispatcher.dispatch(
                solar,
                DeviceType.SOLAR_NODE,
                commandType,
                BigDecimal.valueOf(resolvedPower),
                desiredStatus.name(),
                reason);
    }
}
