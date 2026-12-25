package com.gridweaver.backend.Repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.GridNode;

public interface GridNodeRepository extends JpaRepository<GridNode, UUID> {

    boolean existsByDeviceIdentifier(String deviceIdentifier);

    Optional<GridNode> findByDeviceIdentifier(String deviceIdentifier);
}
