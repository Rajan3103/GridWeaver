package com.gridweaver.backend.NodeRegistration;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gridweaver.backend.Entity.GridNode.NodeType;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SolarNodeRegistrationRequest;
import com.gridweaver.backend.Repository.SolarNodeRepository;

@Service
public class SolarNodeRegisterationService {

    private final SolarNodeRepository solarNodeRepository;
    private final NodeRegistrationSupport registrationSupport;

    public SolarNodeRegisterationService(
            SolarNodeRepository solarNodeRepository,
            NodeRegistrationSupport registrationSupport) {
        this.solarNodeRepository = solarNodeRepository;
        this.registrationSupport = registrationSupport;
    }

    @Transactional
    public NodeRegistrationResponse registerSolarNode(SolarNodeRegistrationRequest request) {
        String deviceIdentifier = registrationSupport.normalizeAndCheckUnique(request.getDeviceIdentifier());

        SolarNode newSolarNode = new SolarNode();
        String rawToken = registrationSupport.initializeCommonFields(
                newSolarNode,
                deviceIdentifier,
                NodeType.SOLAR,
                request.getLatitude(),
                request.getLongitude());

        newSolarNode.setRatedPower(request.getRatedPower());
        newSolarNode.setCurrentPowerOutput(0.0);
        newSolarNode.setTemperature(null);
        newSolarNode.setTotalEnergyGenerated(0.0);
        newSolarNode.setOperationalStatus(OperationalStatus.INACTIVE);
        newSolarNode.setDesiredStatus(OperationalStatus.INACTIVE);
        newSolarNode.setTargetPowerLimit(request.getRatedPower());

        SolarNode saved = registrationSupport.saveNode(solarNodeRepository, newSolarNode, deviceIdentifier);
        return registrationSupport.buildResponse(saved, DeviceType.SOLAR_NODE, rawToken);
    }
}
