package com.shopdesk.conversation;

import java.time.Instant;
import java.util.List;

/** sources: tên tài liệu hoặc đơn hàng mà câu trả lời của bot dựa vào, rỗng với các tin khác. */
public record MessageResponse(long id, SenderType sender, String content, List<String> sources, Instant createdAt) {

    static MessageResponse from(Message message) {
        return new MessageResponse(message.getId(), message.getSenderType(), message.getContent(),
                message.getSources(), message.getCreatedAt());
    }
}
