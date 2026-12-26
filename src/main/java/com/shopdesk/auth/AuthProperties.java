package com.shopdesk.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("shopdesk.auth")
record AuthProperties(String jwtSecret, Duration accessTokenTtl, Duration refreshTokenTtl) {

    AuthProperties {
        // Dừng ngay lúc khởi động, thay vì chạy với khóa dễ đoán
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("SHOPDESK_JWT_SECRET phải có ít nhất 32 ký tự");
        }
    }

    /** Record tự sinh toString() có cả khóa; ghi đè để khóa không lọt vào log. */
    @Override
    public String toString() {
        return "AuthProperties[accessTokenTtl=%s, refreshTokenTtl=%s]".formatted(accessTokenTtl, refreshTokenTtl);
    }
}
