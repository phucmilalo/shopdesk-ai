package com.shopdesk.common;

import java.util.UUID;

import com.shopdesk.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Các ràng buộc phải do database giữ, kể cả khi code Java có lỗi. */
@IntegrationTest
@Transactional // Hoàn tác dữ liệu sau mỗi test
class SchemaTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void orderCodeIsUniqueWithinOneShop() {
        long shop = insertShop();
        insertOrder(shop, "DH001");

        assertThatThrownBy(() -> insertOrder(shop, "DH001")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void twoShopsCanUseTheSameOrderCode() {
        insertOrder(insertShop(), "DH001");
        long otherShop = insertShop();

        assertThatCode(() -> insertOrder(otherShop, "DH001")).doesNotThrowAnyException();
    }

    @Test
    void emailIsUniqueAcrossShops() {
        insertUser(insertShop(), "a@example.com");
        long otherShop = insertShop();

        assertThatThrownBy(() -> insertUser(otherShop, "a@example.com")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void shopPublicKeyIsUnique() {
        insertShop("same-key");

        assertThatThrownBy(() -> insertShop("same-key")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void refreshTokenHashIsUnique() {
        long user = insertUser(insertShop(), "a@example.com");
        insertRefreshToken(user);

        assertThatThrownBy(() -> insertRefreshToken(user)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void conversationCannotBeAssignedToAnotherShopsAgent() {
        long agentOfOtherShop = insertUser(insertShop(), "agent@example.com");
        long shop = insertShop();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO conversations (shop_id, visitor_token_hash, status, assigned_to)
                VALUES (?, ?, 'ASSIGNED', ?)
                """, shop, "0".repeat(64), agentOfOtherShop))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("foreign key");
    }

    private long insertShop() {
        return insertShop(UUID.randomUUID().toString());
    }

    private long insertShop(String publicKey) {
        return jdbc.queryForObject("INSERT INTO shops (name, public_key) VALUES ('Shop', ?) RETURNING id",
                Long.class, publicKey);
    }

    private void insertRefreshToken(long userId) {
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) VALUES (?, ?, now())",
                userId, "0".repeat(64));
    }

    private long insertUser(long shopId, String email) {
        return jdbc.queryForObject("""
                INSERT INTO users (shop_id, email, full_name, password_hash, role)
                VALUES (?, ?, 'Tên', 'hash', 'AGENT') RETURNING id
                """, Long.class, shopId, email);
    }

    private void insertOrder(long shopId, String code) {
        jdbc.update("INSERT INTO orders (shop_id, code, customer_phone, status) VALUES (?, ?, '0900000000', 'PENDING')",
                shopId, code);
    }
}
