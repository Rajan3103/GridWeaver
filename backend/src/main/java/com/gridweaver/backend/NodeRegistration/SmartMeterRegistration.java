package com.gridweaver.backend.NodeRegistration;

import javax.management.RuntimeErrorException;

import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SmartMeterRegistrationRequest;
import com.gridweaver.backend.Repository.SmartMeterRepository;
import com.gridweaver.backend.Service.DeviceCredentialService;

import ch.qos.logback.core.pattern.parser.Node;

public class SmartMeterRegistration {
    SmartMeterRepository smartMeterRepository;
    DeviceCredentialService deviceCredentialService;
    SmartMeterRegistration(SmartMeterRepository smartMeterRepository,DeviceCredentialService deviceCredentialService){
        this.smartMeterRepository=smartMeterRepository;
        this.deviceCredentialService=deviceCredentialService;
    }

    NodeRegistrationResponse  registerSmartMeter(SmartMeterRegistrationRequest registerSmartMeterRequest){
        String deviceIdentifier = registerSmartMeterRequest.getDeviceIdentifier();
        SmartMeter existingSolarNode = smartMeterRepository.findByDeviceIdentifier(deviceIdentifier).orElse(null);

        if(existingSolarNode !=null){
           throw new RuntimeException("device already exists");
        }
        else{
            SmartMeter newSmartMeter = new SmartMeter();

            String secret_token = deviceCredentialService.generateToken();


            String hashToken = deviceCredentialService.hashToken(secret_token);

            newSmartMeter.setHashToken(secret_token);

            newSmartMeter.setConsumerType(registerSmartMeterRequest.getConsumerType());
            newSmartMeter.setCurrentPowerConsumption(0.0);
            newSmartMeter.setMaxLoad(registerSmartMeterRequest.getMaxLoad());
            newSmartMeter.setTotalEnergyConsumed(0.0);


            newSmartMeter.setVoltage(registerSmartMeterRequest.getVoltage());
            newSmartMeter.setCurrent(registerSmartMeterRequest.getCurrent());
            newSmartMeter.setPowerFactor(registerSmartMeterRequest.getPowerFactor());
            newSmartMeter.setFrequency(registerSmartMeterRequest.getFrequency());

            smartMeterRepository.save(newSmartMeter);

            NodeRegistrationResponse response = new NodeRegistrationResponse();
            response.setDeviceId(newSmartMeter.getId().toString());
            response.setDeviceIdentifier(deviceIdentifier);
            response.setDeviceType(DeviceType.SMART_METER);
            response.setSecret_token(secret_token);

            return response;

        }
    }
}
