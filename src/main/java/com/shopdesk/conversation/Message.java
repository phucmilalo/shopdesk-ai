package com.shopdesk.conversation;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "messages")
class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long conversationId;

    @Enumerated(EnumType.STRING)
    private SenderType senderType;

    private String content;

    private Instant createdAt = Instant.now();

    protected Message() {
        // JPA cần constructor rỗng
    }

    Message(Long conversationId, SenderType senderType, String content) {
        this.conversationId = conversationId;
        this.senderType = senderType;
        this.content = content;
    }

    Long getId() {
        return id;
    }

    SenderType getSenderType() {
        return senderType;
    }

    String getContent() {
        return content;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
