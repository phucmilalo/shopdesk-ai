package com.shopdesk.common;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Người đang gọi API là ai và thuộc shop nào, lấy từ JWT đã kiểm tra chữ ký.
 * Service luôn lấy shop_id từ đây, không nhận từ request.
 */
@Component
public class CurrentShop {

    public static final String SHOP_ID_CLAIM = "shop_id";

    public long shopId() {
        return jwt().<Number>getClaim(SHOP_ID_CLAIM).longValue();
    }

    public long userId() {
        return Long.parseLong(jwt().getSubject());
    }

    private Jwt jwt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt;
        }
        throw new IllegalStateException("CurrentShop chỉ dùng được trong API đã đăng nhập");
    }
}
