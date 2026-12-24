package com.gridweaver.backend.Service;

import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.gridweaver.backend.DeviceHandling.DeviceSession;

import lombok.Data;
@Data
public class ConnectionRegistry {
    private final ConcurrentHashMap<UUID, Socket> socketSession=new ConcurrentHashMap();

    private final ConcurrentHashMap<Socket, DeviceSession> device=new ConcurrentHashMap();


}
