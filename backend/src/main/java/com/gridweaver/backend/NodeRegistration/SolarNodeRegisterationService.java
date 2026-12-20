package com.gridweaver.backend.NodeRegistration;

import org.springframework.stereotype.Service;

import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.NodeRegistration.DTO.SolarNodeRegistrationRequest;
import com.gridweaver.backend.Repository.SolarNodeRepository;
@Service
public class SolarNodeRegisterationService {
    SolarNodeRepository solarNodeRepository;
  SolarNodeRegisterationService(SolarNodeRepository solarNodeRepository){
    this.solarNodeRepository=solarNodeRepository;
  }
    //needed Dto
    void registerSolarNode(SolarNodeRegistrationRequest solarNodeRegistrationRequest){
        String deviceIdentifier = solarNodeRegistrationRequest.getDeviceIdentifier();
        SolarNode existingSolarNode = solarNodeRepository.findByDeviceIdentifier(deviceIdentifier).orElse(null);

        if(existingSolarNode !=null){
           // return "node already exists"
        }
        else{
            SolarNode newSolarNode = new  SolarNode();

            newSolarNode.setRatedPower(solarNodeRegistrationRequest.getRatedPower());
            newSolarNode.setCurrentPowerOutput(0.0);
            newSolarNode.setTemperature(null);
            newSolarNode.setTotalEnergyGenerated(0.0);
            newSolarNode.setOperationalStatus(OperationalStatus.INACTIVE);
            newSolarNode.setLatitude(solarNodeRegistrationRequest.getLatitude());
            newSolarNode.setLongitude(solarNodeRegistrationRequest.getLongitude());

            solarNodeRepository.save(newSolarNode);
        }
    }
}
