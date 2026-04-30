package org.jim.aichatservice.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.user.Role;
import org.jim.aichatservice.user.User;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * Internal-service path matcher.  Any URI under
     * {@code /api/v1/<module>/internal/} is treated as a service-to-service
     * route whose authentication is handled by the controller layer (it
     * validates the {@code internalKey} JWT itself via
     * {@code TokenService#validateAndExtractUserId}).  We intentionally use a
     * regex rather than an enumerated prefix list so that newly-added internal
     * controllers cannot silently slip past this filter when a developer
     * forgets to extend the list \u2014 a defense-in-depth posture against the
     * historical bug where {@code /api/v1/<new-module>/internal/} routes were
     * accidentally exposed to user JWT validation (or worse, accepted any
     * Bearer token).
     */
    private static final Pattern INTERNAL_PATH_PATTERN =
            Pattern.compile("^/api/v1/[^/]+/internal(?:/.*)?$");

    private final ObjectMapper objectMapper;
    private final TokenService tokenService;

    // Internal service endpoints validate their own token (internalKey) in the
    // controller layer.  Skip user-JWT validation entirely for these paths so
    // that a valid internal Bearer token is not rejected by this filter.
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri != null && INTERNAL_PATH_PATTERN.matcher(uri).matches();
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        // No token present — pass through; Spring Security will reject if the
        // endpoint requires authentication.
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length());

        // Token present but invalid (expired, tampered, etc.) — reject immediately
        // so the client knows to refresh rather than receiving a misleading error.
        if (!tokenService.isAccessTokenValid(token)) {
            log.warn("JWT rejected, path={} reason=invalid or expired", request.getRequestURI());
            writeUnauthorized(response, "Token expired or invalid");
            return;
        }

        String username = tokenService.extractUsername(token);
        Long userId = tokenService.extractUserId(token);
        String roleStr = tokenService.extractRole(token);

        if (username != null && userId != null
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            // Build a minimal User principal directly from JWT claims.
            // This avoids a database round-trip on every authenticated request
            // while still providing the id, username, and role that controllers need.
            Role role = roleStr != null ? Role.valueOf(roleStr) : Role.USER;
            User userPrincipal = User.builder()
                    .id(userId)
                    .username(username)
                    .role(role)
                    .build();

            UsernamePasswordAuthenticationToken auth =
                    new UsernamePasswordAuthenticationToken(
                            userPrincipal, null, userPrincipal.getAuthorities());
            auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiResponse.error(message));
    }
}
