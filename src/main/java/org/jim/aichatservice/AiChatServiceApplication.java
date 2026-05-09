package org.jim.aichatservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
@EnableScheduling
public class AiChatServiceApplication {

    public static void main(String[] args) {
        // Exclude private/loopback ranges from any system-level SOCKS proxy.
        // Without this, JVM routes ALL TCP sockets (including PostgreSQL JDBC) through
        // the system SOCKS proxy (e.g. a VPN/proxy tool on the dev machine).
        // When that proxy is not running the pool drains with "Connection refused".
        bypassSocksProxyForInternalHosts();
        SpringApplication.run(AiChatServiceApplication.class, args);
    }

    private static void bypassSocksProxyForInternalHosts() {
        String internalHosts = "localhost|127.*|10.*|172.16.*|172.17.*|172.18.*|172.19.*"
                + "|172.20.*|172.21.*|172.22.*|172.23.*|172.24.*|172.25.*|172.26.*|172.27.*"
                + "|172.28.*|172.29.*|172.30.*|172.31.*|192.168.*|*.local";
        String existing = System.getProperty("socksNonProxyHosts", "");
        System.setProperty("socksNonProxyHosts",
                existing.isBlank() ? internalHosts : existing + "|" + internalHosts);
    }

}
