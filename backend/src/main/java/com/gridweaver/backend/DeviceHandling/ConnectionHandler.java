package com.gridweaver.backend.DeviceHandling;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import java.util.Optional;


import org.springframework.boot.web.server.servlet.Session;

import com.gridweaver.backend.DeviceHandling.DTO.BatteryTelemetry;
import com.gridweaver.backend.DeviceHandling.DTO.DeviceAuthenticationRequest;
import com.gridweaver.backend.DeviceHandling.DTO.SmartMeterTelemetry;

import com.gridweaver.backend.DeviceHandling.DTO.SolarTelemetry;
import com.gridweaver.backend.Entity.SocketSession;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.SmartMeterRepository;
import com.gridweaver.backend.Repository.SocketSessionRepository;
import com.gridweaver.backend.Repository.SolarNodeRepository;

import tools.jackson.databind.JsonNode;

import tools.jackson.databind.ObjectMapper;

import com.gridweaver.backend.Entity.BatteryNode;

import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.Exceptions.UnAuthenticatedDeviceException;
import com.gridweaver.backend.Exceptions.UndefinedMessageTypeException;
import com.gridweaver.backend.Entity.SmartMeter;

public class ConnectionHandler {
    private SocketSessionRepository socketSessionRepository;

    private ObjectMapper objectMapper;

    private BatteryNodeRepository batteryNodeRepository;
    private SolarNodeRepository solarNodeRepository;
    private SmartMeterRepository smartMeterRepository;

    ConnectionHandler(SocketSessionRepository socketSessionRepository,BatteryNodeRepository batteryNodeRepository,SolarNodeRepository solarNodeRepository,SmartMeterRepository smartMeterRepository){
      this.socketSessionRepository=socketSessionRepository;
      this.batteryNodeRepository=batteryNodeRepository;
      this.solarNodeRepository=solarNodeRepository;
      this.smartMeterRepository=smartMeterRepository;
    }
   public void handle(Socket socket){

      boolean running = true;


      try(socket;
        BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8));

        BufferedWriter bufferedWriter= new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8))
      ){

      String message;

      try{
            while((message=bufferedReader.readLine())!=null){
        JsonNode json = objectMapper.readTree(message);

        String messageType=json.get("messageType").asString();

        if(messageType=="AUTHENTICATION"){
           handleAuthentication(message);
        }

        if(messageType=="TELEMETRY"){
          handleTelemetry(json);
        }
        else{
          throw new UndefinedMessageTypeException("invalid message type");
        }

      }
      } catch(IOException ignored){}

      } catch(IOException ignored){}

    }

private void handleAuthentication(String message){
    DeviceAuthenticationRequest request = objectMapper.readValue(message,DeviceAuthenticationRequest.class);

    String deviceIdentifier=request.getDeviceIdentifier();

    SocketSession session = socketSessionRepository.findByDeviceIdentifier(deviceIdentifier);

    if(session!=null){
      throw new UnAuthenticatedDeviceException("device is unauthenticated");
    }

    else{
      session = new SocketSession();

      session.setDeviceId(request.getDeviceId());
      session.setDeviceIdentifier(deviceIdentifier);
      session.setAuthenticated(true);

      socketSessionRepository.save(session);

    }

}

boolean isAuthenticated(UUID deviceId){
 SocketSession socketSession= socketSessionRepository.findByDeviceId(deviceId);
 if(socketSession==null){
  return false;
 }
 return true;
}

void handleTelemetry(JsonNode json){

  String deviceType=json.get("deviceType").asString();

  if(deviceType=="BATTERY_NODE"){
    handleBatteryTelemetry(json.asString());
  }
  else if(deviceType=="SOLAR_NODE"){

  }
  else if(deviceType=="SMART_METER"){

  }

  else{
    //this needs to be handled
    throw new RuntimeException("unknown device type");
  }
}

void handleBatteryTelemetry(String message){

  BatteryTelemetry telemetry = objectMapper.readValue(message,BatteryTelemetry.class);
  UUID deviceId = telemetry.getDeviceId();

  if(!isAuthenticated(deviceId)){
    throw new UnAuthenticatedDeviceException("device is unauthenticated");
  }
  BatteryNode batteryNode = batteryNodeRepository.findById(deviceId).orElse(null);

  if(batteryNode==null){
    throw new DeviceNotFountException("device not found");
  }

  batteryNode.setStoredEnergy(telemetry.getStoredEnergyKw());
  batteryNode.setCurrentChargingPower(telemetry.getCurrentChargingPower());
  batteryNode.setCurrentDischargingPower(telemetry.getCurrentDischargingPower());
  batteryNode.setTotalEnergyCharged(telemetry.getTotalEnergyCharged());
  batteryNode.setTotalEnergyDischarged(telemetry.getTotalEnergyDischarged());
  batteryNode.setCurrrentState(telemetry.getCurretnState());
  batteryNode.setTemperature(telemetry.getTemperature());

  batteryNodeRepository.save(batteryNode);
//need to add sequence number and message type
}

public void handleSolarTelemetry(String message){
  SolarTelemetry telemetry = objectMapper.readValue(message,SolarTelemetry.class);

  UUID deviceId = telemetry.getDeviceId();
  if(!isAuthenticated(deviceId)){
    throw new UnAuthenticatedDeviceException("device is unauthenticated");

  }
SolarNode solarNode = solarNodeRepository.findById(deviceId).orElse(null);

if(solarNode==null){
  throw new DeviceNotFountException("device not found");
}
solarNode.setCurrentPowerOutput(telemetry.getCurrentPowerOutput());
solarNode.setTotalEnergyGenerated(telemetry.getTotalEnergyGenerated());

solarNode.setTemperature(telemetry.getTemperature());

solarNode.setOperationalStatus(telemetry.getOperationalStatus());

solarNodeRepository.save(solarNode);
}

public void handleSmartMeterTelemetry(String message){
SmartMeterTelemetry telemetry = objectMapper.readValue(message,SmartMeterTelemetry.class);

UUID deviceId = telemetry.getDeviceId();
if(!isAuthenticated(deviceId)){
  throw new UnAuthenticatedDeviceException("device is unauthenticated");

}

SmartMeter smartMeter = smartMeterRepository.findById(deviceId).orElse(null);

if(smartMeter==null){
throw new DeviceNotFountException("device is not found");
}
smartMeter.setCurrentPowerConsumption(telemetry.getCurrentPowerConsumption());
smartMeter.setTotalEnergyConsumed(telemetry.getTotalEnergyConsumed());
smartMeter.setVoltage(telemetry.getVoltage());
smartMeter.setCurrent(telemetry.getCurrent());
smartMeter.setPowerFactor(telemetry.getPowerFactor());
smartMeter.setFrequency(telemetry.getFrequency());
smartMeterRepository.save(smartMeter);

}
}
