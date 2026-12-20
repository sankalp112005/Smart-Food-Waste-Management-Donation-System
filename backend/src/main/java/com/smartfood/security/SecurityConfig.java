package com.smartfood.security;

import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless JWT security configuration with role-based endpoint protection and env-driven CORS.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final String allowedOrigins;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            @Value("${app.cors.allowed-origins:http://localhost:5173}") String allowedOrigins) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, accessDeniedEx) -> {
                            res.setStatus(HttpStatus.FORBIDDEN.value());
                            res.setContentType("application/json");
                            res.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Access denied\"}");
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/donors/*/trust").hasAnyRole("DONOR", "NGO", "ADMIN")
                        .requestMatchers("/api/donors/**").hasAnyRole("DONOR", "ADMIN")
                        .requestMatchers("/api/ngos/**").hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/donations").hasRole("DONOR")
                        .requestMatchers(HttpMethod.GET, "/api/donations/available").hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/donations/my").hasRole("DONOR")
                        .requestMatchers(HttpMethod.GET, "/api/donations/requests/my").hasRole("NGO")
                        .requestMatchers(HttpMethod.GET, "/api/donations/*/requests").hasAnyRole("DONOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/donations/expired-biogas").hasAnyRole("NGO", "ADMIN", "DONOR")
                        .requestMatchers(HttpMethod.POST, "/api/donations/requests/*/verify-pickup").hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/donations/*/request").hasRole("NGO")
                        .requestMatchers(HttpMethod.POST, "/api/donations/*/biogas-claim").hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/donations/*/biogas-dispose").hasAnyRole("NGO", "ADMIN", "DONOR")
                        .requestMatchers(HttpMethod.PUT, "/api/donations/*/status").hasAnyRole("DONOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/donations/statistics").authenticated()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();

        CorsConfiguration config = new CorsConfiguration();
//        config.setAllowedOrigins(origins);
        config.setAllowedOrigins(List.of(
                "http://localhost:5173",
                "https://smartfoodmanag.vercel.app" // apna exact Vercel URL daalo (bina last '/' ke)
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;xx
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
