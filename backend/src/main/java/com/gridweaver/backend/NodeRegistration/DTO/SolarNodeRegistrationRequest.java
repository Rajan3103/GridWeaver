package com.gridweaver.backend.NodeRegistration.DTO;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class SolarNodeRegistrationRequest {

    private String deviceIdentifier;

private Double ratedPower;

private Double latitude;

private Double longitude;
}
