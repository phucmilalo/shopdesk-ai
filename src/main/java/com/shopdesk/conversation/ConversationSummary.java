package com.shopdesk.conversation;

import java.time.Instant;

/** Một dòng trong danh sách hội thoại. assignedTo là id nhân viên đã nhận, rỗng nếu chưa ai nhận. */
public record ConversationSummary(
        Long id, ConversationStatus status, Long assignedTo, Instant createdAt, Instant updatedAt) {
}
