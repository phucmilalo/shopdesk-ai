package com.shopdesk.shop;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.shopdesk.common.ConflictException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nơi duy nhất tạo và đọc tài khoản. Module auth gọi vào đây, không dùng thẳng UserRepository. */
@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    UserService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User create(long shopId, String email, String fullName, String rawPassword, Role role) {
        String normalizedEmail = normalize(email);
        if (users.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Email này đã được dùng");
        }
        return users.save(new User(
                shopId, normalizedEmail, fullName.strip(), passwordEncoder.encode(rawPassword), role));
    }

    public Optional<User> findByEmail(String email) {
        return users.findByEmail(normalize(email));
    }

    public Optional<User> findById(long id) {
        return users.findById(id);
    }

    public Optional<User> findOwnerByGoogleSub(String googleSub) {
        return users.findByGoogleSubAndRole(googleSub, Role.OWNER);
    }

    /** Thay tài khoản Google đã nối trước đó, nếu có. Trả về false nếu người này không còn là chủ shop. */
    @Transactional
    public boolean linkGoogle(long userId, String googleSub) {
        // Hai người cùng nối một lúc thì cả hai qua được bước này, ràng buộc UNIQUE chặn người thứ hai
        if (users.existsByGoogleSubAndIdNot(googleSub, userId)) {
            throw new ConflictException("Tài khoản Google này đã nối với người khác");
        }
        return users.linkGoogle(userId, googleSub) == 1;
    }

    List<User> findByShop(long shopId) {
        return users.findByShopIdOrderById(shopId);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
