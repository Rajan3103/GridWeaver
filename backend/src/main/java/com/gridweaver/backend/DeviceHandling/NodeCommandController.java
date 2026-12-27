package com.gridweaver.backend.DeviceHandling;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gridweaver.backend.DeviceHandling.DTO.ControlCommandResponse;
import com.gridweaver.backend.DeviceHandling.DTO.NodeCommandRequest;
import com.gridweaver.backend.Service.BatteryCommandService;
import com.gridweaver.backend.Service.ControlCommandPersistenceService;
import com.gridweaver.backend.Service.SmartMeterCommandService;
import com.gridweaver.backend.Service.SolarCommandService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/commands")
public class NodeCommandController {

    private final BatteryCommandService batteryCommandService;
    private final SolarCommandService solarCommandService;
    private final SmartMeterCommandService smartMeterCommandService;
    private final ControlCommandPersistenceService persistenceService;

    public NodeCommandController(
            BatteryCommandService batteryCommandService,
            SolarCommandService solarCommandService,
            SmartMeterCommandService smartMeterCommandService,
            ControlCommandPersistenceService persistenceService) {
        this.batteryCommandService = batteryCommandService;
        this.solarCommandService = solarCommandService;
        this.smartMeterCommandService = smartMeterCommandService;
        this.persistenceService = persistenceService;
    }

    @PostMapping("/battery/{deviceId}")
    public ResponseEntity<ControlCommandResponse> sendBatteryCommand(
            @PathVariable UUID deviceId,
            @Valid @RequestBody NodeCommandRequest request) {
        ControlCommandResponse response = batteryCommandService.sendCommand(
                deviceId,
                request.getCommandType(),
                request.getTargetPower(),
                request.getReason());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @PostMapping("/solar/{deviceId}")
    public ResponseEntity<ControlCommandResponse> sendSolarCommand(
            @PathVariable UUID deviceId,
            @Valid @RequestBody NodeCommandRequest request) {
        ControlCommandResponse response = solarCommandService.sendCommand(
                deviceId,
                request.getCommandType(),
                request.getTargetPower(),
                request.getReason());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @PostMapping("/smart-meter/{deviceId}")
    public ResponseEntity<ControlCommandResponse> sendSmartMeterCommand(
            @PathVariable UUID deviceId,
            @Valid @RequestBody NodeCommandRequest request) {
        ControlCommandResponse response = smartMeterCommandService.sendCommand(
                deviceId,
                request.getCommandType(),
                request.getTargetPower(),
                request.getReason());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/{commandId}")
    public ResponseEntity<ControlCommandResponse> getCommand(@PathVariable UUID commandId) {
        return ResponseEntity.ok(persistenceService.getCommand(commandId));
    }

    @GetMapping("/device/{deviceId}")
    public ResponseEntity<List<ControlCommandResponse>> getCommandsForDevice(@PathVariable UUID deviceId) {
        return ResponseEntity.ok(persistenceService.getCommandsForDevice(deviceId));
    }
}
