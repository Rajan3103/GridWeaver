package com.gridweaver.backend.NodeRegistration;

import java.math.BigDecimal;

import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.NodeRegistration.DTO.BatteryNodeRegistrationRequest;
import com.gridweaver.backend.Repository.BatteryNodeRepository;

public class BatteryNodeRegistration {
   BatteryNodeRepository batteryNodeRepository;

   BatteryNodeRegistration(BatteryNodeRepository batteryNodeRepository){
this.batteryNodeRepository=batteryNodeRepository;
   }
    void registerBatteryNode(BatteryNodeRegistrationRequest registerBatteryNodeRequest){
        String deviceIdentifier = registerBatteryNodeRequest.getDeviceIdentifier();
        BatteryNode existingBatteryNode = batteryNodeRepository.findByDeviceIdentifier(deviceIdentifier).orElse(null);

        if(existingBatteryNode !=null){
           // return "node already exists"
        }
        else{
            BatteryNode newBatteryNode = new BatteryNode();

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
        }
}
}
