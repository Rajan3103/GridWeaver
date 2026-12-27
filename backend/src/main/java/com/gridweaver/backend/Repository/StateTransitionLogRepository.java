package com.gridweaver.backend.Repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.StateTransitionLog;

public interface StateTransitionLogRepository extends JpaRepository<StateTransitionLog, UUID> {

    List<StateTransitionLog> findByBatteryNode_IdOrderByTimestampDesc(UUID batteryNodeId);
}
