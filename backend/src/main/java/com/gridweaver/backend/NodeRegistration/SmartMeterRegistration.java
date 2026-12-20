package com.gridweaver.backend.NodeRegistration;

import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.NodeRegistration.DTO.SmartMeterRegistrationRequest;
import com.gridweaver.backend.Repository.SmartMeterRepository;

public class SmartMeterRegistration {
    SmartMeterRepository smartMeterRepository;
    SmartMeterRegistration(SmartMeterRepository smartMeterRepository){
        this.smartMeterRepository=smartMeterRepository;
    }

    void registerSmartMeter(SmartMeterRegistrationRequest registerSmartMeterRequest){
        String deviceIdentifier = registerSmartMeterRequest.getDeviceIdentifier();
        SmartMeter existingSolarNode = smartMeterRepository.findByDeviceIdentifier(deviceIdentifier).orElse(null);

        if(existingSolarNode !=null){
           // return "node already exists"
        }
        else{
            SmartMeter newSmartMeter = new SmartMeter();

            newSmartMeter.setConsumerType(registerSmartMeterRequest.getConsumerType());
            newSmartMeter.setCurrentPowerConsumption(0.0);
            newSmartMeter.setMaxLoad(registerSmartMeterRequest.getMaxLoad());
            newSmartMeter.setTotalEnergyConsumed(0.0);


            newSmartMeter.setVoltage(registerSmartMeterRequest.getVoltage());
            newSmartMeter.setCurrent(registerSmartMeterRequest.getCurrent());
            newSmartMeter.setPowerFactor(registerSmartMeterRequest.getPowerFactor());
            newSmartMeter.setFrequency(registerSmartMeterRequest.getFrequency());



            ;

            smartMeterRepository.save(newSmartMeter);
        }
    }
}
