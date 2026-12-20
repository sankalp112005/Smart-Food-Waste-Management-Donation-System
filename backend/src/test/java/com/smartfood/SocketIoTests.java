package com.smartfood;

import com.corundumstudio.socketio.SocketIOServer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfood.dto.RegisterRequest;
import com.smartfood.model.Role;
import com.smartfood.service.RealtimeEventService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:socketio;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.socketio.enabled=true",
        "app.socketio.host=127.0.0.1",
        "app.socketio.port=19092"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SocketIoTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SocketIOServer socketIOServer;

    @Autowired
    private RealtimeEventService realtimeEventService;

    @Test
    void authenticatesSocketIoHandshakeWithJwtAndAllowsBroadcasts() throws Exception {
        assertThat(socketIOServer).isNotNull();

        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Socket NGO", "ngo@socket.com", "secret123", Role.NGO))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(reg.getResponse().getContentAsString());
        String token = json.get("token").asText();

        HttpClient http = HttpClient.newHttpClient();

        // Missing token -> rejected (401)
        HttpResponse<String> unauth = http.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:19092/socket.io/?EIO=4&transport=polling"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(unauth.statusCode()).isEqualTo(401);

        // Valid JWT -> Engine.IO handshake succeeds (200 with sid)
        HttpResponse<String> auth = http.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:19092/socket.io/?EIO=4&transport=polling&token=" + token))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(auth.statusCode()).isEqualTo(200);
        assertThat(auth.body()).contains("\"sid\"");

        // Broadcast helper executes cleanly with active server
        realtimeEventService.notifyDonationChanged("DONATION_CREATED", 1L, 1L, "AVAILABLE");
    }
}
