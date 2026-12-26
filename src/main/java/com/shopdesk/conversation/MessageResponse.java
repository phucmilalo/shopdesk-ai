package com.shopdesk.conversation;

import java.time.Instant;

public record MessageResponse(long id, SenderType sender, String content, Instant createdAt) {

    static MessageResponse from(Message message) {
        return new MessageResponse(
                message.getId(), message.getSenderType(), message.getContent(), message.getCreatedAt());
    }
}
