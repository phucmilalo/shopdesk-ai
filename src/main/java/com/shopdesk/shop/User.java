package com.shopdesk.shop;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Chủ shop hoặc nhân viên. Khách nhắn tin không có tài khoản nên không nằm ở đây. */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private Long shopId;

    private String email;

    private String fullName;

    private String passwordHash;

    @Enumerated(EnumType.STRING)
    private Role role;

    /** Mã tài khoản Google đã nối, rỗng nếu chưa nối. */
    private String googleSub;

    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    protected User() {
        // JPA cần constructor rỗng
    }

    User(Long shopId, String email, String fullName, String passwordHash, Role role) {
        this.shopId = shopId;
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public Long getShopId() {
        return shopId;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public boolean isGoogleLinked() {
        return googleSub != null;
    }
}
