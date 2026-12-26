package com.shopdesk.knowledge;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Tài liệu của shop, ví dụ chính sách đổi trả. Bot chỉ trả lời dựa trên các tài liệu này. */
@Entity
@Table(name = "documents")
class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private Long shopId;

    private String title;

    private String content;

    // shortcut: chưa có embedding nên lưu xong là READY, đổi thành PROCESSING khi có tìm kiếm theo nghĩa
    @Enumerated(EnumType.STRING)
    private DocumentStatus status = DocumentStatus.READY;

    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    private Instant updatedAt = createdAt;

    protected Document() {
        // JPA cần constructor rỗng
    }

    Document(Long shopId, String title, String content) {
        this.shopId = shopId;
        this.title = title;
        this.content = content;
    }

    void update(String title, String content) {
        this.title = title;
        this.content = content;
        this.updatedAt = Instant.now();
    }

    Long getId() {
        return id;
    }

    String getTitle() {
        return title;
    }

    String getContent() {
        return content;
    }

    DocumentStatus getStatus() {
        return status;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
