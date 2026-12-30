package com.gridweaver.backend.Service;

import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.gridweaver.backend.DeviceHandling.DeviceSession;

@Component
public class ConnectionRegistry {

    private final ConcurrentHashMap<UUID, DeviceSession> activeByDeviceId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, DeviceSession> activeBySessionId = new ConcurrentHashMap<>();
    private final Set<Socket> openSockets = ConcurrentHashMap.newKeySet();

    public void registerRawSocket(Socket socket) {
        if (socket != null) {
            openSockets.add(socket);
        }
    }

    public void unregisterRawSocket(Socket socket) {
        if (socket == null) {
            return;
        }
        openSockets.remove(socket);
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }

    public void registerAuthenticatedSession(DeviceSession session) {
        activeBySessionId.put(session.getSessionId(), session);
        DeviceSession previous = activeByDeviceId.put(session.getDeviceId(), session);
        if (previous != null && previous != session) {
            activeBySessionId.remove(previous.getSessionId(), previous);
            previous.close();
            unregisterRawSocket(previous.getSocket());
        }
    }

    /**
     * Atomically removes this session only if no newer session replaced it for the same deviceId.
     *
     * @return true if this session was the active session for the device
     */
    public boolean unregisterSession(DeviceSession session) {
        if (session == null) {
            return false;
        }
        activeBySessionId.remove(session.getSessionId(), session);
        return activeByDeviceId.remove(session.getDeviceId(), session);
    }

    public Optional<DeviceSession> getSessionByDeviceId(UUID deviceId) {
        return Optional.ofNullable(activeByDeviceId.get(deviceId));
    }

    public Optional<DeviceSession> getSessionBySessionId(UUID sessionId) {
        return Optional.ofNullable(activeBySessionId.get(sessionId));
    }

    public int getActiveSessionCount() {
        return activeByDeviceId.size();
    }

    public int getOpenSocketCount() {
        return openSockets.size();
    }

    public void closeAll() {
        List<DeviceSession> sessions = new ArrayList<>(activeBySessionId.values());
        for (DeviceSession session : sessions) {
            unregisterSession(session);
            session.close();
        }
        List<Socket> sockets = new ArrayList<>(openSockets);
        for (Socket socket : sockets) {
            unregisterRawSocket(socket);
        }
    }
}
