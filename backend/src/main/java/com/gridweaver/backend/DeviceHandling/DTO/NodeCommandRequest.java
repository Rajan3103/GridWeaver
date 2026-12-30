package com.gridweaver.backend.DeviceHandling.DTO;

import com.gridweaver.backend.Entity.ControlCommand.CommandType;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

@Data
public class NodeCommandRequest {

    @NotNull(message = "commandType is required")
    private CommandType commandType;

    @PositiveOrZero(message = "targetPower must be >= 0")
    private Double targetPower;

    private String reason;
}
