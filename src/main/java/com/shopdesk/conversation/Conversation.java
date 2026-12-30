package com.shopdesk.conversation;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Trạng thái chỉ đổi bằng câu UPDATE có điều kiện trong ConversationRepository, nên ở đây không có setter. */
@Entity
@Table(name = "conversations")
class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private Long shopId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 64, updatable = false)
    private String visitorTokenHash;

    // shortcut: chưa có bot nên hội thoại vào thẳng hàng chờ, đổi thành BOT khi bot trả lời được
    @Enumerated(EnumType.STRING)
    private ConversationStatus status = ConversationStatus.WAITING;

    private Long assignedTo;

    private int failedOrderLookups;

    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    private Instant updatedAt = createdAt;

    protected Conversation() {
        // JPA cần constructor rỗng
    }

    Conversation(Long shopId, String visitorTokenHash) {
        this.shopId = shopId;
        this.visitorTokenHash = visitorTokenHash;
    }

    Long getId() {
        return id;
    }

    Long getShopId() {
        return shopId;
    }

    boolean isAssignedTo(long userId) {
        return assignedTo != null && assignedTo == userId;
    }

    ConversationStatus getStatus() {
        return status;
    }
}
