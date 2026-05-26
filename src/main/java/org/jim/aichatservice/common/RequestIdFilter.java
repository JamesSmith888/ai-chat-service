package org.jim.aichatservice.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Extracts or generates a request correlation ID and places it in SLF4J MDC
 * so that all log lines within the same request share a traceable identifier.
 *
 * <p>If the incoming request carries an {@code X-Request-Id} header (propagated
 * from Flutter → Python → Java), that value is used directly.  Otherwise a
 * short random UUID prefix is generated as fallback.
 *
 * <p>Must be registered <em>before</em> all other filters in the Spring Security
 * chain so that MDC is available throughout the entire request lifecycle.
 */
@Component
public class RequestIdFilter extends OncePerRequestFilter {

    private static final String HEADER_NAME = "X-Request-Id";
    private static final String MDC_KEY = "request_id";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String requestId = request.getHeader(HEADER_NAME);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString().substring(0, 8);
        }
        MDC.put(MDC_KEY, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
