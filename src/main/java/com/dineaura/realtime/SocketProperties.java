package com.dineaura.realtime;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cau hinh Socket.IO (prefix "app.socket"). Socket.IO chay chung Tomcat va chung port voi API
 * tai duong dan /socket.io/ (giong backend Express cu), nen khong co cau hinh port rieng.
 */
@ConfigurationProperties(prefix = "app.socket")
public record SocketProperties(Boolean enabled) {
    public boolean isEnabled() {
        return enabled == null || enabled;
    }
}
