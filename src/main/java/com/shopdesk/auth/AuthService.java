package com.shopdesk.auth;

import java.util.Optional;

import com.shopdesk.shop.Role;
import com.shopdesk.shop.Shop;
import com.shopdesk.shop.ShopService;
import com.shopdesk.shop.User;
import com.shopdesk.shop.UserService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AuthService {

    record Tokens(String accessToken, String refreshToken) {
    }

    private final ShopService shops;
    private final UserService users;
    private final TokenService tokens;
    private final PasswordEncoder passwordEncoder;
    private final String dummyHash;

    AuthService(ShopService shops, UserService users, TokenService tokens, PasswordEncoder passwordEncoder) {
        this.shops = shops;
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode("khong-phai-mat-khau-that");
    }

    /** Tạo shop và chủ shop trong một transaction: email trùng thì shop vừa tạo cũng bị hủy. */
    @Transactional
    public Tokens register(RegisterRequest request) {
        Shop shop = shops.create(request.shopName());
        User owner = users.create(
                shop.getId(), request.email(), request.fullName(), request.password(), Role.OWNER);
        return issueTokens(owner);
    }

    public Tokens login(LoginRequest request) {
        User user = users.findByEmail(request.email()).orElse(null);
        // Email không tồn tại vẫn so mật khẩu với một hash giả. Nếu trả lời ngay thì người ngoài
        // đo thời gian phản hồi là biết email nào có tài khoản.
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !passwordMatches) {
            throw new BadCredentialsException("Email hoặc mật khẩu không đúng");
        }
        return issueTokens(user);
    }

    /** Rỗng nếu tài khoản Google này chưa được nối với chủ shop nào. */
    public Optional<Tokens> loginWithGoogle(String googleSub) {
        return users.findOwnerByGoogleSub(googleSub).map(this::issueTokens);
    }

    /** Đọc lại người dùng từ database, nên token mới luôn mang vai trò hiện tại. */
    public Tokens refresh(String refreshToken) {
        return tokens.consumeRefreshToken(refreshToken)
                .flatMap(users::findById)
                .map(this::issueTokens)
                .orElseThrow(() -> new BadCredentialsException("Phiên đăng nhập đã hết, hãy đăng nhập lại"));
    }

    public void logout(String refreshToken) {
        tokens.revokeRefreshToken(refreshToken);
    }

    private Tokens issueTokens(User user) {
        return new Tokens(tokens.createAccessToken(user), tokens.createRefreshToken(user));
    }
}
