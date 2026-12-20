package com.smartfood.config;

import com.corundumstudio.socketio.AuthorizationResult;
import com.corundumstudio.socketio.Configuration;
import com.corundumstudio.socketio.HandshakeData;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.smartfood.model.User;
import com.smartfood.repository.UserRepository;
import com.smartfood.security.CustomUserDetailsService;
import com.smartfood.security.JwtService;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Configures and manages the Netty Socket.IO server with JWT handshake authentication
 * and per-role / per-user rooms for real-time updates.
 */
@org.springframework.context.annotation.Configuration
@ConditionalOnProperty(name = "app.socketio.enabled", havingValue = "true", matchIfMissing = true)
public class SocketIoConfig {

    private static final Logger log = LoggerFactory.getLogger(SocketIoConfig.class);

    @Bean
    public SocketIOServer socketIOServer(
            @Value("${app.socketio.host:0.0.0.0}") String host,
            @Value("${app.socketio.port:9092}") int port,
            @Value("${app.cors.allowed-origins:http://localhost:5173}") String allowedOrigins,
            JwtService jwtService,
            CustomUserDetailsService userDetailsService,
            UserRepository userRepository) {

        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();

        Configuration config = new Configuration();
        config.setHostname(host);
        config.setPort(port);
        config.setAllowCustomRequests(true);
        config.setPingInterval(25000);
        config.setPingTimeout(60000);
        if (origins.size() == 1) {
            config.setOrigin(origins.get(0));
        }

        config.setAuthorizationListener(data -> {
            String origin = data.getHttpHeaders().get("Origin");
            if (origin != null && !origins.isEmpty() && !origins.contains(origin)) {
                return AuthorizationResult.FAILED_AUTHORIZATION;
            }
            String token = extractToken(data);
            if (token == null || token.isBlank()) {
                return AuthorizationResult.FAILED_AUTHORIZATION;
            }
            try {
                String email = jwtService.extractUsername(token);
                UserDetails userDetails = userDetailsService.loadUserByUsername(email);
                if (jwtService.isTokenValid(token, userDetails)) {
                    return AuthorizationResult.SUCCESSFUL_AUTHORIZATION;
                }
            } catch (RuntimeException ex) {
                log.debug("Rejected Socket.IO handshake: {}", ex.getMessage());
            }
            return AuthorizationResult.FAILED_AUTHORIZATION;
        });

        SocketIOServer server = new SocketIOServer(config);
        server.addConnectListener(client -> attachRooms(client, jwtService, userRepository));
        return server;
    }

    @Bean
    public SmartLifecycle socketIoLifecycle(SocketIOServer server) {
        return new SmartLifecycle() {
            private volatile boolean running = false;

            @Override
            public void start() {
                server.start();
                running = true;
                log.info("Socket.IO server started on {}:{}",
                        server.getConfiguration().getHostname(),
                        server.getConfiguration().getPort());
            }

            @Override
            public void stop() {
                if (running) {
                    server.stop();
                    running = false;
                    log.info("Socket.IO server stopped");
                }
            }

            @Override
            public boolean isRunning() {
                return running;
            }
        };
    }

    private void attachRooms(
            SocketIOClient client,
            JwtService jwtService,
            UserRepository userRepository) {
        String token = extractToken(client.getHandshakeData());
        if (token == null) {
            client.disconnect();
            return;
        }
        try {
            String email = jwtService.extractUsername(token);
            User user = userRepository.findByEmail(email).orElse(null);
            if (user == null) {
                client.disconnect();
                return;
            }
            client.set("userId", user.getId());
            client.set("role", user.getRole().name());
            client.joinRoom("role:ALL");
            client.joinRoom("role:" + user.getRole().name());
            client.joinRoom("user:" + user.getId());
        } catch (RuntimeException ex) {
            client.disconnect();
        }
    }

    private static String extractToken(HandshakeData data) {
        String queryToken = data.getSingleUrlParam("token");
        if (queryToken != null && !queryToken.isBlank()) {
            return queryToken;
        }
        String authHeader = data.getHttpHeaders().get("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }
}
