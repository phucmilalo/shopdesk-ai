package com.shopdesk.auth;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import com.shopdesk.auth.AuthService.Tokens;
import com.shopdesk.common.ConflictException;
import com.shopdesk.common.CurrentShop;
import com.shopdesk.shop.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Nối tài khoản Google và đăng nhập bằng Google. Hai việc dùng chung đường đi sang Google rồi quay về;
 * Spring Security kiểm tra state, nonce, PKCE và chữ ký trước khi gọi onSuccess.
 * HttpSession chỉ sống từ lúc sang Google tới lúc quay về, API vẫn không dùng phiên.
 */
// shortcut: phiên nằm trong bộ nhớ nên chỉ đúng với một máy chủ, chuyển sang chỗ lưu chung khi chạy nhiều máy
@RestController
@Conditional(GoogleLoginConfig.Configured.class)
class GoogleLogin {

    private static final Logger log = LoggerFactory.getLogger(GoogleLogin.class);

    static final String PENDING_LINK = "pendingGoogleLink";
    private static final Duration LINK_TTL = Duration.ofMinutes(5);

    /**
     * Ai đang nối. Gắn với state của đúng lần sang Google đó: bỏ giữa chừng rồi người khác bấm đăng nhập thì
     * lần đăng nhập có state khác, nên không bao giờ bị hiểu thành nối.
     */
    record PendingLink(String state, long userId, Instant expiresAt) {
    }

    record LinkStarted(String url) {
    }

    private final OAuth2AuthorizationRequestResolver requests;
    private final AuthService auth;
    private final UserService users;
    private final CurrentShop currentShop;
    private final RefreshCookie refreshCookie;

    GoogleLogin(OAuth2AuthorizationRequestResolver requests, AuthService auth, UserService users,
            CurrentShop currentShop, RefreshCookie refreshCookie) {
        this.requests = requests;
        this.auth = auth;
        this.users = users;
        this.currentShop = currentShop;
        this.refreshCookie = refreshCookie;
    }

    /** Lệnh điều hướng sang Google không mang được access token, nên phải ghi lại người đang nối từ trước. */
    @PostMapping("/api/auth/google/link")
    @PreAuthorize("hasRole('OWNER')")
    LinkStarted startLinking(HttpServletRequest request, HttpServletResponse response) {
        OAuth2AuthorizationRequest google = requests.resolve(request, GoogleLoginConfig.REGISTRATION_ID);
        // Cùng chỗ lưu mặc định của oauth2Login. Mỗi phiên chỉ giữ một lần sang Google, lần sau thay lần trước.
        new HttpSessionOAuth2AuthorizationRequestRepository().saveAuthorizationRequest(google, request, response);
        request.getSession().setAttribute(PENDING_LINK,
                new PendingLink(google.getState(), currentShop.userId(), Instant.now().plus(LINK_TTL)));
        return new LinkStarted(google.getAuthorizationRequestUri());
    }

    void onSuccess(HttpServletRequest request, HttpServletResponse response, Authentication google)
            throws IOException {
        PendingLink link = finish(request);
        String googleSub = google.getName();
        if (link != null) {
            response.sendRedirect(link(link, googleSub));
            return;
        }
        Optional<Tokens> tokens = auth.loginWithGoogle(googleSub);
        tokens.ifPresent(issued ->
                response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.holding(issued.refreshToken())));
        // Không đưa token vào URL: trang chính tự xin access token bằng cookie vừa đặt
        response.sendRedirect(tokens.isPresent() ? "/" : "/login.html?google=not-linked");
    }

    void onFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        // Chỉ ghi loại lỗi, vì nội dung lỗi có thể chứa dữ liệu từ URL hoặc từ Google
        log.info("Không hoàn tất được lượt đăng nhập Google: {}", ex.getClass().getSimpleName());
        response.sendRedirect(finish(request) != null ? "/?google=failed#staff" : "/login.html?google=failed");
    }

    private String link(PendingLink link, String googleSub) {
        try {
            boolean linked = Instant.now().isBefore(link.expiresAt()) && users.linkGoogle(link.userId(), googleSub);
            return linked ? "/#staff" : "/?google=failed#staff";
        } catch (ConflictException | DataIntegrityViolationException ex) {
            return "/?google=taken#staff";
        }
    }

    /** Hủy phiên. Trả về việc nối đang chờ nếu lần quay về này là của nó, rỗng nếu là đăng nhập. */
    private static PendingLink finish(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        PendingLink link = (PendingLink) session.getAttribute(PENDING_LINK);
        session.invalidate();
        return link != null && link.state().equals(request.getParameter("state")) ? link : null;
    }
}
