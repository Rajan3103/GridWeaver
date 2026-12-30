package com.gridweaver.backend.Repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gridweaver.backend.Entity.GridZone;

public interface GridZoneRepository extends JpaRepository<GridZone, UUID> {

    Optional<GridZone> findByName(String name);
}
