package org.jim.aichatservice.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;

import java.lang.reflect.Method;

/**
 * Configures the {@code @Async} executor and registers a global uncaught-exception
 * handler for all {@code @Async} methods.
 *
 * <p>Without an {@link AsyncUncaughtExceptionHandler}, exceptions thrown by
 * {@code @Async void} methods (e.g. {@code UserApiConfigService.invalidatePythonCacheAsync})
 * are silently swallowed — callers never learn about the failure and the system
 * continues with stale cached data.  This handler ensures all async failures are
 * at least logged at WARN level so on-call engineers can diagnose cache drift.</p>
 *
 * <p>The thread-pool size is configured in {@code application.yml} under
 * {@code spring.task.execution.pool}; this class does not override the executor
 * bean so the YAML values take precedence.</p>
 */
@Slf4j
@Configuration
public class AsyncConfig implements AsyncConfigurer {

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return new LoggingAsyncUncaughtExceptionHandler();
    }

    private static final class LoggingAsyncUncaughtExceptionHandler
            implements AsyncUncaughtExceptionHandler {

        @Override
        public void handleUncaughtException(
                Throwable ex,
                Method method,
                Object... params) {
            log.warn(
                "@Async method threw an uncaught exception — "
                    + "class={} method={} params={}",
                method.getDeclaringClass().getSimpleName(),
                method.getName(),
                summariseParams(params),
                ex
            );
        }

        private static String summariseParams(Object[] params) {
            if (params == null || params.length == 0) return "[]";
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < params.length; i++) {
                if (i > 0) sb.append(", ");
                // Do not log full object state; just type + limited string repr.
                Object p = params[i];
                if (p == null) {
                    sb.append("null");
                } else {
                    String repr = String.valueOf(p);
                    sb.append(repr.length() > 60 ? repr.substring(0, 60) + "…" : repr);
                }
            }
            sb.append(']');
            return sb.toString();
        }
    }
}
