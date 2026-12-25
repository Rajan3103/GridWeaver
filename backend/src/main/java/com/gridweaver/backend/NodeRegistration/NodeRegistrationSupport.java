package com.gridweaver.backend.NodeRegistration;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;

import com.gridweaver.backend.Entity.GridNode;
import com.gridweaver.backend.Entity.GridNode.ConnectionStatus;
import com.gridweaver.backend.Entity.GridNode.NodeType;
import com.gridweaver.backend.Exceptions.DuplicateDeviceException;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse.DeviceType;
import com.gridweaver.backend.Repository.GridNodeRepository;
import com.gridweaver.backend.Service.DeviceCredentialService;

@Component
public class NodeRegistrationSupport {

    private final GridNodeRepository gridNodeRepository;
    private final DeviceCredentialService deviceCredentialService;
    private final String socketHost;
    private final String socketPort;

    public NodeRegistrationSupport(
            GridNodeRepository gridNodeRepository,
            DeviceCredentialService deviceCredentialService) {
        this(gridNodeRepository, deviceCredentialService, "localhost", "9090");
    }

    @Autowired
    public NodeRegistrationSupport(
            GridNodeRepository gridNodeRepository,
            DeviceCredentialService deviceCredentialService,
            @Value("${gridweaver.socket.host:localhost}") String socketHost,
            @Value("${gridweaver.socket.port:9090}") String socketPort) {
        this.gridNodeRepository = gridNodeRepository;
        this.deviceCredentialService = deviceCredentialService;
        this.socketHost = socketHost;
        this.socketPort = socketPort;
    }

    public String normalizeAndCheckUnique(String rawIdentifier) {
        if (rawIdentifier == null || rawIdentifier.isBlank()) {
            throw new IllegalArgumentException("deviceIdentifier must not be blank");
        }
        String normalized = rawIdentifier.trim();
        if (gridNodeRepository.existsByDeviceIdentifier(normalized)) {
            throw new DuplicateDeviceException("Device already exists: " + normalized);
        }
        return normalized;
    }

    public String initializeCommonFields(
            GridNode node,
            String deviceIdentifier,
            NodeType nodeType,
            Double latitude,
            Double longitude) {
        String rawToken = deviceCredentialService.generateToken();
        String hashedToken = deviceCredentialService.hashToken(rawToken);

        node.setDeviceIdentifier(deviceIdentifier);
        node.setNodeType(nodeType);
        node.setHashToken(hashedToken);
        node.setConnectionStatus(ConnectionStatus.OFFLINE);
        node.setEnabled(true);
        node.setLatitude(latitude);
        node.setLongitude(longitude);

        return rawToken;
    }

    public <T extends GridNode> T saveNode(
            JpaRepository<T, UUID> repository,
            T node,
            String deviceIdentifier) {
        try {
            return repository.save(node);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateDeviceException("Device already exists: " + deviceIdentifier);
        }
    }

    public NodeRegistrationResponse buildResponse(
            GridNode savedNode,
            DeviceType deviceType,
            String rawToken) {
        NodeRegistrationResponse response = new NodeRegistrationResponse();
        response.setDeviceId(savedNode.getId().toString());
        response.setDeviceIdentifier(savedNode.getDeviceIdentifier());
        response.setDeviceType(deviceType);
        response.setSecret_token(rawToken);
        response.setSocketHost(socketHost);
        response.setSocketPort(socketPort);
        return response;
    }
}
