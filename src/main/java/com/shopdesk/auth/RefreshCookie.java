package com.shopdesk.auth;

import java.time.Duration;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** Nơi duy nhất tạo cookie refresh, để đăng nhập bằng mật khẩu và bằng Google luôn đặt cookie giống nhau. */
@Component
class RefreshCookie {

    static final String NAME = "refresh_token";

    private final AuthProperties properties;

    RefreshCookie(AuthProperties properties) {
        this.properties = properties;
    }

    String holding(String refreshToken) {
        return build(refreshToken, properties.refreshTokenTtl());
    }

    String cleared() {
        return build("", Duration.ZERO);
    }

    private static String build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
