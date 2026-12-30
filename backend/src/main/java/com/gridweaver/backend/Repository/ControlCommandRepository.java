package com.gridweaver.backend.Repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.ControlCommand;

public interface ControlCommandRepository extends JpaRepository<ControlCommand, UUID> {

    List<ControlCommand> findByGridNode_IdOrderByCreatedAtDesc(UUID gridNodeId);
}
