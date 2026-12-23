package com.gridweaver.backend.Service;

import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import lombok.Data;
@Data
public class ConnectionRegistry {
    private final ConcurrentHashMap socketSession=new ConcurrentHashMap<UUID,Socket>();

    private final ConcurrentHashMap device=new ConcurrentHashMap<Socket,UUID>();


}
