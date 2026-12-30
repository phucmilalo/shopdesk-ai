package com.shopdesk.auth;

import java.time.Duration;
import java.time.Instant;

import com.shopdesk.auth.AuthService.Tokens;
import com.shopdesk.common.AttemptLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Access token trả trong body để JavaScript gắn vào header.
 * Refresh token nằm trong cookie HttpOnly nên JavaScript không đọc được, kể cả khi trang bị chèn mã độc.
 */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    static final String REFRESH_COOKIE = "refresh_token";

    record TokenResponse(String accessToken) {
    }

    private final AuthService auth;
    private final AuthProperties properties;

    // Đếm theo IP chứ không theo email: khóa theo email thì ai cũng khóa được tài khoản của người khác
    private final AttemptLimiter failedLogins = new AttemptLimiter(10, Duration.ofMinutes(15));
    private final AttemptLimiter registrations = new AttemptLimiter(10, Duration.ofHours(1));

    AuthController(AuthService auth, AuthProperties properties) {
        this.auth = auth;
        this.properties = properties;
    }

    @PostMapping("/register")
    ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        if (!registrations.tryAcquire(http.getRemoteAddr(), Instant.now())) {
            throw tooManyAttempts("Có quá nhiều lượt đăng ký từ mạng của bạn, hãy thử lại sau một giờ");
        }
        return withTokens(HttpStatus.CREATED, auth.register(request));
    }

    @PostMapping("/login")
    ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String address = http.getRemoteAddr();
        // Tính trước là một lần sai, đúng thì trả lại. Nếu chờ kiểm tra xong mới tính thì gửi cùng lúc sẽ vượt giới hạn.
        if (!failedLogins.tryAcquire(address, Instant.now())) {
            throw tooManyAttempts("Bạn đăng nhập sai quá nhiều lần, hãy thử lại sau 15 phút");
        }
        Tokens tokens = auth.login(request);
        failedLogins.release(address);
        return withTokens(HttpStatus.OK, tokens);
    }

    @PostMapping("/refresh")
    ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        if (refreshToken == null) {
            throw new BadCredentialsException("Bạn chưa đăng nhập");
        }
        return withTokens(HttpStatus.OK, auth.refresh(refreshToken));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        if (refreshToken != null) {
            auth.logout(refreshToken);
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO))
                .build();
    }

    private static ResponseStatusException tooManyAttempts(String message) {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, message);
    }

    private ResponseEntity<TokenResponse> withTokens(HttpStatus status, Tokens tokens) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), properties.refreshTokenTtl()))
                .body(new TokenResponse(tokens.accessToken()));
    }

    private static String refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
