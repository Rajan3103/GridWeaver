package com.gridweaver.backend.Entity;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.geo.Polygon;

import jakarta.persistence.Entity;

@Entity
public class GridZone {
private UUID id;

private String name;

private String description;

private Double latitude;

private Double longitude;

//need to work on this attribute
private Polygon boundary;

private List<GridNode> nodes;

private LocalDateTime createdAt;

private LocalDateTime updatedAt;
}
