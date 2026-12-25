package com.gridweaver.backend.Service;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.gridweaver.backend.DeviceHandling.ConnectionHandler;

import jakarta.annotation.PreDestroy;

@Service
public class SocketIngestionService {

    private final ConnectionRegistry connectionRegistry;
    private final ConnectionHandler connectionHandler;
    private final ExecutorService deviceExecutor;
    private final boolean enabled;
    private final int port;
    private final int backlog;
    private final Semaphore connectionPermits;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile ServerSocket serverSocket;

    public SocketIngestionService(
            ConnectionHandler connectionHandler,
            ExecutorService deviceExecutor,
            ConnectionRegistry connectionRegistry) {
        this(connectionHandler, deviceExecutor, connectionRegistry, true, 9090, 1024, 60000);
    }

    @Autowired
    public SocketIngestionService(
            ConnectionHandler connectionHandler,
            ExecutorService deviceExecutor,
            ConnectionRegistry connectionRegistry,
            @Value("${gridweaver.socket.enabled:true}") boolean enabled,
            @Value("${gridweaver.socket.port:9090}") int port,
            @Value("${gridweaver.socket.backlog:1024}") int backlog,
            @Value("${gridweaver.socket.max-connections:60000}") int maxConnections) {
        this.connectionHandler = connectionHandler;
        this.deviceExecutor = deviceExecutor;
        this.connectionRegistry = connectionRegistry;
        this.enabled = enabled;
        this.port = port;
        this.backlog = backlog;
        this.connectionPermits = new Semaphore(maxConnections);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startServer() {
        if (!enabled || running.get()) {
            return;
        }
        try {
            serverSocket = new ServerSocket(port, backlog);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to open TCP server socket on port " + port, e);
        }

        running.set(true);
        Thread.ofVirtual().name("socket-acceptor").start(this::acceptConnections);
    }

    public int getBoundPort() {
        ServerSocket current = this.serverSocket;
        return current != null ? current.getLocalPort() : -1;
    }

    public void acceptConnections() {
        while (running.get()) {
            try {
                Socket socket = serverSocket.accept();
                if (!running.get() || !connectionPermits.tryAcquire()) {
                    closeQuietly(socket);
                    continue;
                }

                connectionRegistry.registerRawSocket(socket);
                try {
                    deviceExecutor.submit(() -> {
                        try {
                            connectionHandler.handle(socket);
                        } finally {
                            connectionRegistry.unregisterRawSocket(socket);
                            connectionPermits.release();
                        }
                    });
                } catch (RejectedExecutionException e) {
                    connectionRegistry.unregisterRawSocket(socket);
                    connectionPermits.release();
                }
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("Socket accept error: " + e.getMessage());
                }
                break;
            }
        }
    }

    @PreDestroy
    public void stopServer() throws IOException {
        running.set(false);
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } finally {
            connectionRegistry.closeAll();
        }
    }

    private static void closeQuietly(Socket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
