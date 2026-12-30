package com.gridweaver.backend.NodeRegistration.DTO.Request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

@Data
public class BatteryNodeRegistrationRequest {

    @NotBlank(message = "deviceIdentifier is required")
    private String deviceIdentifier;

    @NotNull(message = "energyCapacity is required")
    @Positive(message = "energyCapacity must be positive")
    private Double energyCapacity;

    @NotNull(message = "maxChargingPower is required")
    @Positive(message = "maxChargingPower must be positive")
    private Double maxChargingPower;

    @NotNull(message = "maxDischargingPower is required")
    @Positive(message = "maxDischargingPower must be positive")
    private Double maxDischargingPower;

    @PositiveOrZero(message = "minChargingPower must be >= 0")
    private Double minChargingPower;

    @NotNull(message = "maxChargeThreshold is required")
    @Positive(message = "maxChargeThreshold must be positive")
    private Double maxChargeThreshold;

    @NotNull(message = "minChargeThreshold is required")
    @PositiveOrZero(message = "minChargeThreshold must be >= 0")
    private Double minChargeThreshold;

    @NotNull(message = "chargingEfficiency is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "chargingEfficiency must be > 0")
    @DecimalMax(value = "100.0", message = "chargingEfficiency must be <= 100")
    private Double chargingEfficiency;

    @NotNull(message = "latitude is required")
    @DecimalMin(value = "-90.0", message = "latitude must be >= -90.0")
    @DecimalMax(value = "90.0", message = "latitude must be <= 90.0")
    private Double latitude;

    @NotNull(message = "longitude is required")
    @DecimalMin(value = "-180.0", message = "longitude must be >= -180.0")
    @DecimalMax(value = "180.0", message = "longitude must be <= 180.0")
    private Double longitude;
}
