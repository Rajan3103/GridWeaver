package com.gridweaver.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.gridweaver.backend.Entity.BatteryNode;
import com.gridweaver.backend.Entity.BatteryNode.BatteryState;
import com.gridweaver.backend.Entity.GridNode.ConnectionStatus;
import com.gridweaver.backend.Entity.GridNode.NodeType;
import com.gridweaver.backend.Entity.SmartMeter;
import com.gridweaver.backend.Entity.SolarNode;
import com.gridweaver.backend.Entity.SolarNode.OperationalStatus;
import com.gridweaver.backend.NodeRegistration.DTO.Reponse.NodeRegistrationResponse;
import com.gridweaver.backend.Repository.BatteryNodeRepository;
import com.gridweaver.backend.Repository.ControlCommandRepository;
import com.gridweaver.backend.Repository.GridNodeRepository;
import com.gridweaver.backend.Repository.SmartMeterRepository;
import com.gridweaver.backend.Repository.SolarNodeRepository;
import com.gridweaver.backend.Repository.StateTransitionLogRepository;
import com.gridweaver.backend.Service.DeviceCredentialService;
import com.gridweaver.backend.Service.NodeCommandDispatcher;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest
class DeviceRegistrationIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GridNodeRepository gridNodeRepository;

    @Autowired
    private SolarNodeRepository solarNodeRepository;

    @Autowired
    private BatteryNodeRepository batteryNodeRepository;

    @Autowired
    private SmartMeterRepository smartMeterRepository;

    @Autowired
    private DeviceCredentialService deviceCredentialService;

    @Autowired
    private ControlCommandRepository controlCommandRepository;

    @Autowired
    private StateTransitionLogRepository stateTransitionLogRepository;

    @Autowired
    private NodeCommandDispatcher nodeCommandDispatcher;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        nodeCommandDispatcher.clearRuntimeTracking();
        stateTransitionLogRepository.deleteAll();
        controlCommandRepository.deleteAll();
        gridNodeRepository.deleteAll();
    }

    @Test
    void registerSolarNodeStoresHashedTokenAndInitialDefaults() throws Exception {
        String body = """
                {
                  "deviceIdentifier": "SOLAR-ZONE1-001",
                  "ratedPower": 12.5,
                  "latitude": 12.9716,
                  "longitude": 77.5946
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/v1/devices/solar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deviceIdentifier").value("SOLAR-ZONE1-001"))
                .andExpect(jsonPath("$.deviceType").value("SOLAR_NODE"))
                .andExpect(jsonPath("$.secret_token").isNotEmpty())
                .andExpect(jsonPath("$.socketHost").value("localhost"))
                .andExpect(jsonPath("$.socketPort").value("9090"))
                .andReturn();

        NodeRegistrationResponse response = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                NodeRegistrationResponse.class);

        SolarNode saved = solarNodeRepository.findById(UUID.fromString(response.getDeviceId())).orElseThrow();
        assertThat(saved.getDeviceIdentifier()).isEqualTo("SOLAR-ZONE1-001");
        assertThat(saved.getNodeType()).isEqualTo(NodeType.SOLAR);
        assertThat(saved.getConnectionStatus()).isEqualTo(ConnectionStatus.OFFLINE);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.getOperationalStatus()).isEqualTo(OperationalStatus.INACTIVE);
        assertThat(saved.getHashToken()).isNotEqualTo(response.getSecret_token());
        assertThat(deviceCredentialService.verifyToken(response.getSecret_token(), saved.getHashToken())).isTrue();
    }

    @Test
    void registerBatteryNodeAndSmartMeterAndRejectCrossTypeDuplicates() throws Exception {
        String batteryBody = """
                {
                  "deviceIdentifier": "BATT-ZONE1-001",
                  "energyCapacity": 100.0,
                  "maxChargingPower": 25.0,
                  "maxDischargingPower": 25.0,
                  "minChargeThreshold": 15.0,
                  "maxChargeThreshold": 90.0,
                  "chargingEfficiency": 0.95,
                  "latitude": 12.97,
                  "longitude": 77.59
                }
                """;

        MvcResult batteryResult = mockMvc.perform(post("/api/v1/devices/battery")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batteryBody))
                .andExpect(status().isCreated())
                .andReturn();

        NodeRegistrationResponse batteryResp = objectMapper.readValue(
                batteryResult.getResponse().getContentAsString(),
                NodeRegistrationResponse.class);
        BatteryNode battery = batteryNodeRepository.findById(UUID.fromString(batteryResp.getDeviceId())).orElseThrow();
        assertThat(battery.getCurrentState()).isEqualTo(BatteryState.IDLE);
        assertThat(battery.getVersion()).isNotNull();
        assertThat(battery.getHashToken()).isNotEqualTo(batteryResp.getSecret_token());

        String meterBody = """
                {
                  "deviceIdentifier": "METER-ZONE1-001",
                  "consumerType": "RESIDENTIAL",
                  "maxLoad": 10.0,
                  "voltage": 230.0,
                  "current": 0.0,
                  "powerFactor": 0.98,
                  "frequency": 50.0,
                  "latitude": 12.98,
                  "longitude": 77.60
                }
                """;

        MvcResult meterResult = mockMvc.perform(post("/api/v1/devices/smart-meter")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meterBody))
                .andExpect(status().isCreated())
                .andReturn();

        NodeRegistrationResponse meterResp = objectMapper.readValue(
                meterResult.getResponse().getContentAsString(),
                NodeRegistrationResponse.class);
        SmartMeter meter = smartMeterRepository.findById(UUID.fromString(meterResp.getDeviceId())).orElseThrow();
        assertThat(meter.getLatitude()).isEqualTo(12.98);
        assertThat(meter.getLongitude()).isEqualTo(77.60);

        String duplicateSolarWithBatteryIdentifier = """
                {
                  "deviceIdentifier": "BATT-ZONE1-001",
                  "ratedPower": 5.0,
                  "latitude": 12.97,
                  "longitude": 77.59
                }
                """;

        mockMvc.perform(post("/api/v1/devices/solar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateSolarWithBatteryIdentifier))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidPayloadsWithBadRequest() throws Exception {
        String invalidSolar = """
                {
                  "deviceIdentifier": " ",
                  "ratedPower": -5.0,
                  "latitude": 120.0,
                  "longitude": 77.59
                }
                """;

        mockMvc.perform(post("/api/v1/devices/solar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidSolar))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.deviceIdentifier").exists())
                .andExpect(jsonPath("$.errors.ratedPower").exists())
                .andExpect(jsonPath("$.errors.latitude").exists());

        String invalidThresholds = """
                {
                  "deviceIdentifier": "BATT-BAD-THRESH",
                  "energyCapacity": 100.0,
                  "maxChargingPower": 25.0,
                  "maxDischargingPower": 25.0,
                  "minChargeThreshold": 90.0,
                  "maxChargeThreshold": 50.0,
                  "chargingEfficiency": 0.95,
                  "latitude": 12.97,
                  "longitude": 77.59
                }
                """;

        mockMvc.perform(post("/api/v1/devices/battery")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidThresholds))
                .andExpect(status().isBadRequest());
    }
}
