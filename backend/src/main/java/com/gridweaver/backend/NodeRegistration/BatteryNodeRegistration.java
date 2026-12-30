package com.gridweaver.backend.NodeRegistration;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.GridNode.NodeType;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.NodeRegistration.DTO.Request.BatteryNodeRegistrationRequest;
import com.gridweaver.backend.Repository.BatteryNodeRepository;

@Service
public class BatteryNodeRegistration {

    private final BatteryNodeRepository batteryNodeRepository;
    private final NodeRegistrationSupport registrationSupport;

    public BatteryNodeRegistration(
            BatteryNodeRepository batteryNodeRepository,
            NodeRegistrationSupport registrationSupport) {
        this.batteryNodeRepository = batteryNodeRepository;
        this.registrationSupport = registrationSupport;
    }

    @Transactional
    public NodeRegistrationResponse registerBatteryNode(BatteryNodeRegistrationRequest request) {
        if (request.getMinChargeThreshold() >= request.getMaxChargeThreshold()) {
            throw new IllegalArgumentException("minChargeThreshold must be less than maxChargeThreshold");
        }
        if (request.getMinChargingPower() != null
                && request.getMinChargingPower() > request.getMaxChargingPower()) {
            throw new IllegalArgumentException("minChargingPower must be <= maxChargingPower");
        }

        String deviceIdentifier = registrationSupport.normalizeAndCheckUnique(request.getDeviceIdentifier());

        BatteryNode newBatteryNode = new BatteryNode();
        String rawToken = registrationSupport.initializeCommonFields(
                newBatteryNode,
                deviceIdentifier,
                NodeType.BATTERY,
                request.getLatitude(),
                request.getLongitude());

        newBatteryNode.setEnergyCapacity(request.getEnergyCapacity());
        newBatteryNode.setMaxChargingPower(request.getMaxChargingPower());
        newBatteryNode.setMaxDischargingPower(request.getMaxDischargingPower());
        newBatteryNode.setMinChargeThreshold(request.getMinChargeThreshold());
        newBatteryNode.setMaxChargeThreshold(request.getMaxChargeThreshold());
        newBatteryNode.setChargingEfficiency(request.getChargingEfficiency());
        newBatteryNode.setStoredEnergy(0.0);
        newBatteryNode.setCurrentChargingPower(0.0);
        newBatteryNode.setCurrentDischargingPower(0.0);
        newBatteryNode.setTotalEnergyCharged(0.0);
        newBatteryNode.setTotalEnergyDischarged(0.0);
        newBatteryNode.setCurrentState(BatteryState.IDLE);
        newBatteryNode.setDesiredState(BatteryState.IDLE);

        BatteryNode saved = registrationSupport.saveNode(batteryNodeRepository, newBatteryNode, deviceIdentifier);
        return registrationSupport.buildResponse(saved, DeviceType.BATTERY_NODE, rawToken);
    }
}
