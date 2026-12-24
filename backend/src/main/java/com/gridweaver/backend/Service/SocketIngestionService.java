package com.gridweaver.backend.Service;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import com.gridweaver.backend.DeviceHandling.ConnectionHandler;
import com.gridweaver.backend.DeviceHandling.DeviceSession;

import jakarta.annotation.PreDestroy;

public class SocketIngestionService {
   private final ConnectionRegistry connectionRegistry;

    private final ConnectionHandler connectionHandlerService;

    private final VirtualThreadService virtualThreadService;

    private final ExecutorService deviceExecutor;

   private  ServerSocket serverSocket;

   private  boolean running=false;

   SocketIngestionService(ConnectionHandler connectionHandler,VirtualThreadService virtualThreadService,ExecutorService deviceExecutor,ConnectionRegistry connectionRegistry){
    this.virtualThreadService=virtualThreadService;
    this.connectionHandlerService=connectionHandler;
    this.deviceExecutor=deviceExecutor;
    this.connectionRegistry=connectionRegistry;
   }

   @EventListener(ApplicationReadyEvent.class)
   public void startServer(){

    try{
         serverSocket = new ServerSocket(9090);
    }

    catch(IOException e){
       throw new RuntimeException("unable to open a server socket",e);
    }

    running=true;
    Thread.ofVirtual().start(this :: acceptConnections);

    System.out.print("tcp server started");
   }

   public void acceptConnections(){
     while(running){
        try{
            Socket socket = serverSocket.accept();
            connectionRegistry.getDevice().put(socket,null);

            if(!running){
                relaseSocket(socket);
                break;
            }

            try{
                deviceExecutor.submit(()->{
                    try{
                        connectionHandlerService.handle(socket);
                    }

                    finally{
                        relaseSocket(socket);
                    }
                });
            }  catch(RejectedExecutionException e){
                relaseSocket(socket);
            }
        } catch(IOException e){
            if(running){
                System.err.println(e.getMessage());
            }

            break;
        }


     }
   }

   public void relaseSocket(Socket socket){

     DeviceSession deviceSession = connectionRegistry.getDevice().get(socket);



    connectionRegistry.getDevice().remove(socket);
    connectionRegistry.getSocketSession().remove(deviceSession);
    try{
        socket.close();
    }
    catch(IOException ignored){}
   }

   @PreDestroy
  public void stopServer() throws IOException{

    running = false;

    try{
        if(serverSocket!=null){
            serverSocket.close();
        }

    } finally{
        connectionRegistry.getDevice().forEach((socket, session) -> this.relaseSocket(socket));
    }
  }
}
