package com.shopdesk.conversation;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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

    /** Tên các nguồn của câu trả lời, chỉ tin của bot mới có. Lưu tên tại lúc trả lời, vì tài liệu có thể bị xóa sau đó. */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> sources;

    private Instant createdAt = Instant.now();

    protected Message() {
        // JPA cần constructor rỗng
    }

    Message(Long conversationId, SenderType senderType, String content) {
        this(conversationId, senderType, content, null);
    }

    Message(Long conversationId, SenderType senderType, String content, List<String> sources) {
        this.conversationId = conversationId;
        this.senderType = senderType;
        this.content = content;
        this.sources = sources;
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

    List<String> getSources() {
        return sources == null ? List.of() : sources;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
