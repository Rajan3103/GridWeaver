package com.gridweaver.backend.NodeRegistration.DTO.Request;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class SolarNodeRegistrationRequest {

    private String deviceIdentifier;

private Double ratedPower;

private Double latitude;

private Double longitude;
}
