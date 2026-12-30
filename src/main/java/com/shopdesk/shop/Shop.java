package com.shopdesk.shop;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "shops")
public class Shop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    /** Mã công khai nằm trong link chat, thay cho id để người ngoài không dò lần lượt được. */
    @Column(updatable = false)
    private String publicKey;

    private boolean botEnabled = true;

    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    protected Shop() {
        // JPA cần constructor rỗng
    }

    Shop(String name, String publicKey) {
        this.name = name;
        this.publicKey = publicKey;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPublicKey() {
        return publicKey;
    }

    public boolean isBotEnabled() {
        return botEnabled;
    }

    void setBotEnabled(boolean botEnabled) {
        this.botEnabled = botEnabled;
    }
}
