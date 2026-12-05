package com.dineaura.realtime;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cau hinh Socket.IO (prefix "app.socket"). Server socket chay port rieng (mac dinh 3801)
 * vi netty-socketio khong chay chung Tomcat cua Spring MVC.
 */
@ConfigurationProperties(prefix = "app.socket")
public record SocketProperties(Boolean enabled, String host, Integer port) {
    public boolean isEnabled() {
        return enabled == null || enabled;
    }

    public String hostOrDefault() {
        return host == null || host.isBlank() ? "0.0.0.0" : host;
    }

    public int portOrDefault() {
        return port == null ? 3801 : port;
    }
}
