package com.gridweaver.backend.DeviceHandling;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;


import org.springframework.boot.web.server.servlet.Session;

import com.gridweaver.backend.DeviceHandling.DTO.BatteryTelemetry;
import com.gridweaver.backend.DeviceHandling.DTO.DeviceAuthenticationRequest;

import com.gridweaver.backend.DeviceHandling.DTO.HeartBeat;
import com.gridweaver.backend.DeviceHandling.DTO.SmartMeterTelemetry;

import com.gridweaver.backend.DeviceHandling.DTO.SolarTelemetry;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.SmartMeterRepository;

import com.gridweaver.backend.Repository.SolarNodeRepository;
import com.gridweaver.backend.Service.ConnectionRegistry;
import com.gridweaver.backend.Service.DeviceCredentialService;
import com.gridweaver.backend.Service.SocketIngestionService;

import tools.jackson.databind.JsonNode;

import tools.jackson.databind.ObjectMapper;

import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.GridNode.ConnectionStatus;
import com.gridweaver.backend.Entity.GridNode.NodeType;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Exceptions.DeviceNotFountException;
import com.gridweaver.backend.Exceptions.UnAuthenticatedDeviceException;
import com.gridweaver.backend.Exceptions.UndefinedMessageTypeException;
import com.gridweaver.backend.Exceptions.UnknownDeviceException;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SolarNode;

public class ConnectionHandler {

    private ObjectMapper objectMapper;

    private BatteryNodeRepository batteryNodeRepository;
    private SolarNodeRepository solarNodeRepository;
    private SmartMeterRepository smartMeterRepository;

    private DeviceCredentialService deviceCredentialService;

    private final ConnectionRegistry connectionRegistry;

    private final SocketIngestionService socketIngestionService;


    ConnectionHandler(SocketIngestionService socketIngestionService,BatteryNodeRepository batteryNodeRepository,SolarNodeRepository solarNodeRepository,SmartMeterRepository smartMeterRepository,ConnectionRegistry connectionRegistry,DeviceCredentialService deviceCredentialService){

      this.batteryNodeRepository=batteryNodeRepository;
      this.solarNodeRepository=solarNodeRepository;
      this.smartMeterRepository=smartMeterRepository;
      this.connectionRegistry=connectionRegistry;
      this.deviceCredentialService=deviceCredentialService;
      this.socketIngestionService = socketIngestionService;
    }
   public void handle(Socket socket){
      UUID deviceId=null;

      try(socket;
        BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8));

        BufferedWriter bufferedWriter= new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8))
      ){

      String message=null;
         socket.setSoTimeout(9000);
      try{
            while((message=bufferedReader.readLine())!=null){
        JsonNode json = objectMapper.readTree(message);

        String messageType=json.get("messageType").asString();

        if(messageType=="AUTHENTICATION"){
           handleAuthentication(message,socket);
        }

        if(messageType=="TELEMETRY"){
          handleTelemetry(json);
        }

        if(messageType=="HEARTBEAT"){
          handleHeartBeat(json);
        }
        else{
          throw new UndefinedMessageTypeException("invalid message type");
        }
      }
      }
       catch (SocketTimeoutException e) {
      }
      finally{
         if(deviceId!=null){
           DeviceSession deviceSession=connectionRegistry.getDevice().get(socket);
           DeviceType deviceType = deviceSession.getDeviceType();
          if(deviceType==DeviceType.BATTERY_NODE){
            BatteryNode batteryNode = batteryNodeRepository.findById(deviceId).orElseThrow(()->new DeviceNotFountException("device not found"));
            batteryNode.setConnectionStatus(ConnectionStatus.OFFLINE);
            batteryNodeRepository.save(batteryNode);
            socketIngestionService.relaseSocket(socket);

          }
          else if (deviceType == DeviceType.SOLAR_NODE) {
            SolarNode solarNode = solarNodeRepository.findById(deviceId)
                .orElseThrow(()->new DeviceNotFountException("device not found"));
                solarNode.setConnectionStatus( ConnectionStatus.OFFLINE);
                solarNodeRepository.save(solarNode);
                socketIngestionService.relaseSocket(socket);

          }
          else if (deviceType == DeviceType.SMART_METER) {
            SmartMeter smartMeter=smartMeterRepository.findById(deviceId)
                .orElseThrow(()-> new DeviceNotFountException("device not found"));
                smartMeter.setConnectionStatus(ConnectionStatus.OFFLINE);
                smartMeterRepository.save(smartMeter);
                socketIngestionService.relaseSocket(socket);
          }
          else{
            throw new UnknownDeviceException("unknown device!");
          }

         }
      }

    }
    catch(IOException ignored){}
  }


private void handleAuthentication(String message,Socket socket){
  //need to rewrite the authentication logic after introducing two hashmaps.
  //need to store socketsession in runtime memory.
    DeviceAuthenticationRequest request = objectMapper.readValue(message,DeviceAuthenticationRequest.class);

    DeviceType deviceType = request.getDeviceType();
    UUID deviceId = request.getDeviceId();

    if(deviceType==DeviceType.BATTERY_NODE){
      if(!batteryNodeRepository.existsById(deviceId)){
         throw new DeviceNotFountException("device not found");

      }

    }

    else if(deviceType==DeviceType.SOLAR_NODE){
      if(!solarNodeRepository.existsById(deviceId)){


        throw new DeviceNotFountException("device not found");
      }


    else if(deviceType==DeviceType.SMART_METER){
      if(!smartMeterRepository.existsById(deviceId)){

            throw new DeviceNotFountException("device not found");
      }
    }
    else{
      throw new UnknownDeviceException("unknown device type");
    }

      DeviceSession deviceSession = new DeviceSession();

      deviceSession.setDeviceId(request.getDeviceId());
      deviceSession.setDeviceIdentifier(request.getDeviceIdentifier());
      deviceSession.setSecretToken(request.getSecretToken());
      deviceSession.setDeviceType(request.getDeviceType());
       connectionRegistry.getDevice().put(socket,deviceSession);
       connectionRegistry.getSocketSession().put(request.getDeviceId(),socket);
    }

}

boolean isAuthenticated(UUID deviceId){

 if(connectionRegistry.getSocketSession().getOrDefault(deviceId, null)!=null){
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
     handleSolarTelemetry(json.asString());
  }
  else if(deviceType=="SMART_METER"){
     handleSmartMeterTelemetry(json.asString());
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

void handleHeartBeat(JsonNode json){
  HeartBeat message = objectMapper.readValue(json.asString(),HeartBeat.class);
  DeviceType deviceType=message.getDeviceType();

  if(deviceType==DeviceType.BATTERY_NODE){
    BatteryNode batteryNode = batteryNodeRepository.findById(message.getDeviceId()).orElse(null);
    if(batteryNode==null){
      throw new DeviceNotFountException("device not found");
    }
    else{
      batteryNode.setLastSeen(message.getTimeStamp());
      batteryNodeRepository.save(batteryNode);

    }
  }
  else if (deviceType == DeviceType.SOLAR_NODE) {
    SolarNode solarNode =solarNodeRepository.findById(message.getDeviceId()).orElse(null);
    if (solarNode== null) {
      throw new DeviceNotFountException("device not found");
    } else {
      solarNode.setLastSeen(message.getTimeStamp());
      solarNodeRepository.save(solarNode);

    }
  }
  else if(deviceType == DeviceType.SMART_METER) {
    SmartMeter smartMeter = smartMeterRepository.findById(message.getDeviceId()).orElse(null);
    if (smartMeter == null) {
      throw new DeviceNotFountException("device not found");
    } else {
      smartMeter.setLastSeen(message.getTimeStamp());
      smartMeterRepository.save(smartMeter);

    }
  }
  else{
    throw new UnknownDeviceException("unknown device type");
  }
}
}
