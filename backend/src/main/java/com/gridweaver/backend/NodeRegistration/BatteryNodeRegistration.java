package com.gridweaver.backend.NodeRegistration;

import java.math.BigDecimal;

import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.NodeRegistration.DTO.Request.BatteryNodeRegistrationRequest;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Service.DeviceCredentialService;

public class BatteryNodeRegistration {
   BatteryNodeRepository batteryNodeRepository;
   DeviceCredentialService deviceCredentialService;

   BatteryNodeRegistration(BatteryNodeRepository batteryNodeRepository,DeviceCredentialService deviceCredentialService){
this.batteryNodeRepository=batteryNodeRepository;
this.deviceCredentialService=deviceCredentialService;
   }
    NodeRegistrationResponse registerBatteryNode(BatteryNodeRegistrationRequest registerBatteryNodeRequest){
        String deviceIdentifier = registerBatteryNodeRequest.getDeviceIdentifier();
        BatteryNode existingBatteryNode = batteryNodeRepository.findByDeviceIdentifier(deviceIdentifier).orElse(null);

       if(existingBatteryNode !=null){
         //this exception need to be handled
           throw new RuntimeException("device already exist");
        }



            BatteryNode newBatteryNode = new BatteryNode();

            String secret_token = deviceCredentialService.generateToken();

            String hashToken = deviceCredentialService.hashToken(secret_token);

            newBatteryNode.setHashToken(secret_token);

            newBatteryNode.setEnergyCapacity(registerBatteryNodeRequest.getEnergyCapacity());
         newBatteryNode.setMaxChargingPower(registerBatteryNodeRequest.getMaxChargingPower());
            newBatteryNode.setMaxDischargingPower(registerBatteryNodeRequest.getMaxDischargingPower());
            newBatteryNode.setMinChargeThreshold(registerBatteryNodeRequest.getMinChargeThreshold());
         newBatteryNode.setMaxChargeThreshold(registerBatteryNodeRequest.getMaxChargeThreshold());
          newBatteryNode.setChargingEfficiency(registerBatteryNodeRequest.getChargingEfficiency());
         newBatteryNode.setStoredEnergy(BigDecimal.ZERO);

          newBatteryNode.setCurrentChargingPower(BigDecimal.ZERO);
           newBatteryNode.setCurrentDischargingPower(BigDecimal.ZERO);
           newBatteryNode.setTotalEnergyCharged(BigDecimal.ZERO);
           newBatteryNode.setTotalEnergyDischarged(BigDecimal.ZERO);
            newBatteryNode.setCurrrentState(BatteryState.IDLE);
           newBatteryNode.setDesiredState(BatteryState.IDLE);
           newBatteryNode.setVersion(0.0);
            newBatteryNode.setLatitude(registerBatteryNodeRequest.getLatitude());
            newBatteryNode.setLongitude(registerBatteryNodeRequest.getLongitude());

            batteryNodeRepository.save(newBatteryNode);

            NodeRegistrationResponse response= new NodeRegistrationResponse();
            response.setDeviceId(newBatteryNode.getId().toString());
            response.setDeviceIdentifier(newBatteryNode.getDeviceIdentifier());
            response.setDeviceType(DeviceType.BATTERY_NODE);
            response.setSecret_token(secret_token);
            return response;

}
}
