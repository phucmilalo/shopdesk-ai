package com.shopdesk.auth;

import java.time.Instant;
import java.util.Optional;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.common.SecretToken;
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
        String token = SecretToken.generate();
        refreshTokens.save(new RefreshToken(
                user.getId(), SecretToken.hash(token), Instant.now().plus(properties.refreshTokenTtl())));
        return token;
    }

    /** Dùng refresh token một lần rồi xóa. Trả về id người dùng, hoặc rỗng nếu token sai, hết hạn hay đã dùng. */
    @Transactional
    Optional<Long> consumeRefreshToken(String token) {
        String tokenHash = SecretToken.hash(token);
        return refreshTokens.findByTokenHash(tokenHash)
                .filter(stored -> refreshTokens.deleteByTokenHash(tokenHash) == 1)
                .filter(stored -> !stored.isExpired(Instant.now()))
                .map(RefreshToken::getUserId);
    }

    @Transactional
    void revokeRefreshToken(String token) {
        refreshTokens.deleteByTokenHash(SecretToken.hash(token));
    }
}
