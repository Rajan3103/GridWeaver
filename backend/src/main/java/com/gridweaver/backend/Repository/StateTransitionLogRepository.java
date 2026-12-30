package com.gridweaver.backend.Repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.StateTransitionLog;
import com.gridweaver.backend.enums.TransitionOutcome;

public interface StateTransitionLogRepository extends JpaRepository<StateTransitionLog, UUID> {

    List<StateTransitionLog> findByBatteryNode_IdOrderByTimestampDesc(UUID batteryNodeId);

    List<StateTransitionLog> findByBatteryNode_IdAndOutcomeOrderByTimestampDesc(
            UUID batteryNodeId,
            TransitionOutcome outcome);
}
