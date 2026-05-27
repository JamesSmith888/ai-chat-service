package org.jim.aichatservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jim.aichatservice.auth.JwtFilter;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.RequestIdFilter;
import org.jim.aichatservice.common.ratelimit.IpRateLimitFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtFilter jwtFilter;
    private final IpRateLimitFilter ipRateLimitFilter;
    private final RequestIdFilter requestIdFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Requires a valid user JWT — must appear before the auth/** wildcard
                .requestMatchers("/api/v1/auth/delete-account").authenticated()
                // Public: register / login / refresh
                .requestMatchers("/api/v1/auth/**").permitAll()
                // Public: anonymous quota (device-based, no user JWT)
                .requestMatchers("/api/v1/quota/**").permitAll()
                // Internal: service-to-service endpoints validate their own internal JWT in each controller
                .requestMatchers("/api/v1/*/internal/**").permitAll()
                // Internal: validated by a separate internal JWT inside the controller
                .requestMatchers("/api/v1/mcp/internal/**").permitAll()
                // Protected: MCP user-facing endpoints require a valid user JWT
                .requestMatchers("/api/v1/mcp/**").authenticated()
                // Internal: skills list for the Python agent (validated by internal JWT inside the controller)
                .requestMatchers("/api/v1/skills/internal/**").permitAll()
                // Protected: skills user-facing endpoints require a valid user JWT
                .requestMatchers("/api/v1/skills/**").authenticated()
                // Internal: API config for the Python agent (validated by internal JWT inside the controller)
                .requestMatchers("/api/v1/apiconfig/internal/**").permitAll()
                // Protected: API config user-facing endpoints require a valid user JWT
                .requestMatchers("/api/v1/apiconfig/**").authenticated()
                // Internal: memory read/write for the Python agent (validated by internal JWT inside the controller)
                .requestMatchers("/api/v1/memory/internal/**").permitAll()
                // Protected: memory user-facing endpoints require a valid user JWT
                .requestMatchers("/api/v1/memory/**").authenticated()
                // Internal: web search config for the Python agent (validated by internal JWT inside the controller)
                .requestMatchers("/api/v1/websearch/internal/**").permitAll()
                // Protected: web search user-facing endpoints require a valid user JWT
                .requestMatchers("/api/v1/websearch/**").authenticated()
                // Internal: subscription creation by the Python agent (internal JWT in controller)
                .requestMatchers("/api/v1/subscriptions/internal/**").permitAll()
                // Protected: subscription CRUD and notification inbox require a valid user JWT
                .requestMatchers("/api/v1/subscriptions/**").authenticated()
                .requestMatchers("/api/v1/notification/**").authenticated()
                // Internal: per-user preferences (e.g. approval_mode) for the Python agent
                .requestMatchers("/api/v1/preferences/internal/**").permitAll()
                // Protected: user-facing preference CRUD requires a valid user JWT
                .requestMatchers("/api/v1/preferences/**").authenticated()
                // Internal: model_catalog lookup for the Python agent (validated by internal JWT inside the controller)
                .requestMatchers("/api/v1/model-catalog/internal/**").permitAll()
                // Protected: catalog browse / admin observability endpoints require a valid user JWT
                .requestMatchers("/api/v1/model-catalog/**").authenticated()
                // Protected: user-facing conversation archive sync/search endpoints require a valid user JWT
                .requestMatchers("/api/v1/conversations/**").authenticated()
                // Internal: device authorization validation for the Python agent (validated by internal JWT inside the controller)
                .requestMatchers("/api/v1/device/internal/**").permitAll()
                // Protected: device authorization user-facing endpoints require a valid user JWT
                .requestMatchers("/api/v1/device/**").authenticated()
                // System settings admin: requires ADMIN role
                .requestMatchers("/api/v1/system-settings/admin/**").hasRole("ADMIN")
                // System settings internal: validated by internal JWT inside the controller
                .requestMatchers("/api/v1/system-settings/internal/**").permitAll()
                // Marketplace admin: requires ADMIN role
                .requestMatchers("/api/v1/marketplace/admin/**").hasRole("ADMIN")
                // Marketplace internal actions are validated by internal JWT inside the controller
                .requestMatchers("/api/v1/marketplace/internal/**").permitAll()
                // Marketplace transactional actions: install / uninstall / rate — require JWT
                .requestMatchers(
                        "/api/v1/marketplace/install",
                        "/api/v1/marketplace/uninstall",
                        "/api/v1/marketplace/rate",
                        "/api/v1/marketplace/my-installs").authenticated()
                // Marketplace browse endpoints: open to anonymous users
                .requestMatchers("/api/v1/marketplace/**").permitAll()
                // Defense-in-depth: require authentication for any path not explicitly
                // permitted above.  The internal/* endpoints that rely on their own JWT
                // validation are already marked permitAll; this catch-all prevents new
                // endpoints from being accidentally exposed without a deliberate decision.
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding("UTF-8");
                    objectMapper.writeValue(
                            response.getWriter(),
                            ApiResponse.error("Authentication required")
                    );
                })
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
            // IP rate-limit fires before JwtFilter so anonymous spam can't even reach
            // the JWT parser.  Authenticated requests are skipped inside the filter.
            .addFilterBefore(ipRateLimitFilter, JwtFilter.class)
            // Request-ID correlation: runs first so MDC is available throughout the entire chain.
            .addFilterBefore(requestIdFilter, IpRateLimitFilter.class);

        return http.build();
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
