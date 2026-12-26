package com.shopdesk.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.common.SecurityConfig;
import com.shopdesk.shop.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hai loại token:
 * access token là JWT sống 15 phút, server không lưu;
 * refresh token là chuỗi ngẫu nhiên sống 14 ngày, server lưu bản băm nên thu hồi được.
 */
@Service
class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtEncoder jwtEncoder;
    private final RefreshTokenRepository refreshTokens;
    private final AuthProperties properties;

    TokenService(JwtEncoder jwtEncoder, RefreshTokenRepository refreshTokens, AuthProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
    }

    String createAccessToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(JwtConfig.ISSUER)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(CurrentShop.SHOP_ID_CLAIM, user.getShopId())
                .claim(SecurityConfig.ROLE_CLAIM, user.getRole().name())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    @Transactional
    String createRefreshToken(User user) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(
                user.getId(), hash(token), Instant.now().plus(properties.refreshTokenTtl())));
        return token;
    }

    /** Dùng refresh token một lần rồi xóa. Trả về id người dùng, hoặc rỗng nếu token sai, hết hạn hay đã dùng. */
    @Transactional
    Optional<Long> consumeRefreshToken(String token) {
        String tokenHash = hash(token);
        return refreshTokens.findByTokenHash(tokenHash)
                .filter(stored -> refreshTokens.deleteByTokenHash(tokenHash) == 1)
                .filter(stored -> !stored.isExpired(Instant.now()))
                .map(RefreshToken::getUserId);
    }

    @Transactional
    void revokeRefreshToken(String token) {
        refreshTokens.deleteByTokenHash(hash(token));
    }

    /** Token đã ngẫu nhiên 256 bit nên SHA-256 là đủ; BCrypt chỉ cần cho mật khẩu do người đặt. */
    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
