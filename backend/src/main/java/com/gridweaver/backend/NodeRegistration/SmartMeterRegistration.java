package com.gridweaver.backend.NodeRegistration;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gridweaver.backend.Entity.GridNode.NodeType;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SmartMeter.LoadControlState;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SmartMeterRegistrationRequest;
import com.gridweaver.backend.Repository.SmartMeterRepository;

@Service
public class SmartMeterRegistration {

    private final SmartMeterRepository smartMeterRepository;
    private final NodeRegistrationSupport registrationSupport;

    public SmartMeterRegistration(
            SmartMeterRepository smartMeterRepository,
            NodeRegistrationSupport registrationSupport) {
        this.smartMeterRepository = smartMeterRepository;
        this.registrationSupport = registrationSupport;
    }

    @Transactional
    public NodeRegistrationResponse registerSmartMeter(SmartMeterRegistrationRequest request) {
        String deviceIdentifier = registrationSupport.normalizeAndCheckUnique(request.getDeviceIdentifier());

        SmartMeter newSmartMeter = new SmartMeter();
        String rawToken = registrationSupport.initializeCommonFields(
                newSmartMeter,
                deviceIdentifier,
                NodeType.SMART_METER,
                request.getLatitude(),
                request.getLongitude());

        newSmartMeter.setConsumerType(request.getConsumerType());
        newSmartMeter.setCurrentPowerConsumption(0.0);
        newSmartMeter.setMaxLoad(request.getMaxLoad());
        newSmartMeter.setTotalEnergyConsumed(0.0);
        newSmartMeter.setVoltage(request.getVoltage());
        newSmartMeter.setCurrent(request.getCurrent());
        newSmartMeter.setPowerFactor(request.getPowerFactor());
        newSmartMeter.setFrequency(request.getFrequency());
        newSmartMeter.setLoadLimitKw(request.getMaxLoad());
        newSmartMeter.setLoadControlState(LoadControlState.NORMAL);

        SmartMeter saved = registrationSupport.saveNode(smartMeterRepository, newSmartMeter, deviceIdentifier);
        return registrationSupport.buildResponse(saved, DeviceType.SMART_METER, rawToken);
    }
}
