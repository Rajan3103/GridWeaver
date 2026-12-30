package com.gridweaver.backend.NodeRegistration.DTO.Request;

import com.gridweaver.backend.Entity.SmartMeter.ConsumerType;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

@Data
public class SmartMeterRegistrationRequest {

    @NotBlank(message = "deviceIdentifier is required")
    private String deviceIdentifier;

    @NotNull(message = "consumerType is required")
    private ConsumerType consumerType;

    @NotNull(message = "maxLoad is required")
    @Positive(message = "maxLoad must be positive")
    private Double maxLoad;

    @Positive(message = "voltage must be positive")
    private Double voltage;

    @PositiveOrZero(message = "current must be >= 0")
    private Double current;

    @DecimalMin(value = "0.0", message = "powerFactor must be >= 0.0")
    @DecimalMax(value = "1.0", message = "powerFactor must be <= 1.0")
    private Double powerFactor;

    @Positive(message = "frequency must be positive")
    private Double frequency;

    @NotNull(message = "latitude is required")
    @DecimalMin(value = "-90.0", message = "latitude must be >= -90.0")
    @DecimalMax(value = "90.0", message = "latitude must be <= 90.0")
    private Double latitude;

    @NotNull(message = "longitude is required")
    @DecimalMin(value = "-180.0", message = "longitude must be >= -180.0")
    @DecimalMax(value = "180.0", message = "longitude must be <= 180.0")
    private Double longitude;
}
