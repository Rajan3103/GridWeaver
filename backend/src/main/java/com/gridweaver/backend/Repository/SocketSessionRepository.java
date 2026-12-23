package com.gridweaver.backend.Repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.SocketSession;

public interface SocketSessionRepository extends JpaRepository<SocketSession,UUID>{

   public SocketSession findByDeviceIdentifier(String deviceIdentifier);


  public  SocketSession findByDeviceId(UUID id);
}
