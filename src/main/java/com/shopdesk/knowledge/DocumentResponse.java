package com.shopdesk.knowledge;

import java.time.Instant;

public record DocumentResponse(long id, String title, String content, DocumentStatus status, Instant updatedAt) {

    static DocumentResponse from(Document document) {
        return new DocumentResponse(document.getId(), document.getTitle(), document.getContent(),
                document.getStatus(), document.getUpdatedAt());
    }
}
