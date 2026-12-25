package com.gridweaver.backend.DeviceHandling;

import java.io.BufferedWriter;
import java.io.IOException;
import java.net.Socket;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;

import lombok.Getter;

@Getter
public class DeviceSession {

    private final UUID sessionId;
    private final UUID deviceId;
    private final String deviceIdentifier;
    private final DeviceType deviceType;
    private final Socket socket;
    private final BufferedWriter writer;
    private final ReentrantLock writeLock = new ReentrantLock();
    private final Instant createdAt;
    private volatile Instant lastHeartbeatAt;
    private final AtomicBoolean authenticated;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicLong lastSequenceNumber = new AtomicLong(-1L);

    public DeviceSession(
            UUID sessionId,
            UUID deviceId,
            String deviceIdentifier,
            DeviceType deviceType,
            Socket socket,
            BufferedWriter writer) {
        Instant now = Instant.now();
        this.sessionId = sessionId;
        this.deviceId = deviceId;
        this.deviceIdentifier = deviceIdentifier;
        this.deviceType = deviceType;
        this.socket = socket;
        this.writer = writer;
        this.createdAt = now;
        this.lastHeartbeatAt = now;
        this.authenticated = new AtomicBoolean(true);
    }

    public boolean isAuthenticated() {
        return authenticated.get() && !closed.get();
    }

    public boolean isClosed() {
        return closed.get();
    }

    public void touchHeartbeat() {
        this.lastHeartbeatAt = Instant.now();
    }

    public boolean sendMessage(String jsonLine) throws IOException {
        if (closed.get() || writer == null) {
            return false;
        }
        writeLock.lock();
        try {
            if (closed.get()) {
                return false;
            }
            writer.write(jsonLine);
            writer.newLine();
            writer.flush();
            return true;
        } finally {
            writeLock.unlock();
        }
    }

    public void close() {
        if (closed.compareAndSet(false, true)) {
            authenticated.set(false);
            try {
                if (socket != null && !socket.isClosed()) {
                    socket.close();
                }
            } catch (IOException ignored) {
            }
        }
    }
}
