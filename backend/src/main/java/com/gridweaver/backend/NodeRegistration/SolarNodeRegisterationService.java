package com.gridweaver.backend.NodeRegistration;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.NodeRegistration.DTO.Request.SolarNodeRegistrationRequest;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Repository.SolarNodeRepository;
import com.gridweaver.backend.Service.DeviceCredentialService;

import ch.qos.logback.core.pattern.parser.Node;
@Service
public class SolarNodeRegisterationService {
    SolarNodeRepository solarNodeRepository;
    DeviceCredentialService deviceCredentialService;
  SolarNodeRegisterationService(SolarNodeRepository solarNodeRepository,DeviceCredentialService deviceCredentialService){
    this.solarNodeRepository=solarNodeRepository;
    this.deviceCredentialService=deviceCredentialService;
  }
    //needed Dto
    NodeRegistrationResponse registerSolarNode(SolarNodeRegistrationRequest solarNodeRegistrationRequest){
        String deviceIdentifier = solarNodeRegistrationRequest.getDeviceIdentifier();
        SolarNode existingSolarNode = solarNodeRepository.findByDeviceIdentifier(deviceIdentifier).orElse(null);

        if(existingSolarNode !=null){
           throw new RuntimeException("device already exists");
        }
        else{
            SolarNode newSolarNode = new  SolarNode();

            String secret_token = deviceCredentialService.generateToken();

            String hashTokenn = deviceCredentialService.hashToken(secret_token);

            newSolarNode.setHashToken(secret_token);

            newSolarNode.setRatedPower(solarNodeRegistrationRequest.getRatedPower());
            newSolarNode.setCurrentPowerOutput(0.0);
            newSolarNode.setTemperature(null);
            newSolarNode.setTotalEnergyGenerated(0.0);
            newSolarNode.setOperationalStatus(OperationalStatus.INACTIVE);
            newSolarNode.setLatitude(solarNodeRegistrationRequest.getLatitude());
            newSolarNode.setLongitude(solarNodeRegistrationRequest.getLongitude());

            solarNodeRepository.save(newSolarNode);

            NodeRegistrationResponse response = new NodeRegistrationResponse();

            response.setDeviceId(newSolarNode.getId().toString());
            response.setDeviceIdentifier(deviceIdentifier);
            response.setDeviceType(DeviceType.SOLAR_NODE);
            response.setSecret_token(secret_token);

            return response;

        }
    }
}
