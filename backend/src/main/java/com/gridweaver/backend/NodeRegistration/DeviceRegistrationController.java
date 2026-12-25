package com.gridweaver.backend.NodeRegistration;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Request.BatteryNodeRegistrationRequest;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SmartMeterRegistrationRequest;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SolarNodeRegistrationRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/devices")
public class DeviceRegistrationController {

    private final SolarNodeRegisterationService solarNodeRegistrationService;
    private final BatteryNodeRegistration batteryNodeRegistration;
    private final SmartMeterRegistration smartMeterRegistration;

    public DeviceRegistrationController(
            SolarNodeRegisterationService solarNodeRegistrationService,
            BatteryNodeRegistration batteryNodeRegistration,
            SmartMeterRegistration smartMeterRegistration) {
        this.solarNodeRegistrationService = solarNodeRegistrationService;
        this.batteryNodeRegistration = batteryNodeRegistration;
        this.smartMeterRegistration = smartMeterRegistration;
    }

    @PostMapping("/solar")
    public ResponseEntity<NodeRegistrationResponse> registerSolarNode(
            @Valid @RequestBody SolarNodeRegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(solarNodeRegistrationService.registerSolarNode(request));
    }

    @PostMapping("/battery")
    public ResponseEntity<NodeRegistrationResponse> registerBatteryNode(
            @Valid @RequestBody BatteryNodeRegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(batteryNodeRegistration.registerBatteryNode(request));
    }

    @PostMapping("/smart-meter")
    public ResponseEntity<NodeRegistrationResponse> registerSmartMeter(
            @Valid @RequestBody SmartMeterRegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(smartMeterRegistration.registerSmartMeter(request));
    }
}
