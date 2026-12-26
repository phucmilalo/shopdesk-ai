package com.shopdesk.conversation;

/** Sự kiện: hội thoại mới hoặc vừa đổi trạng thái. */
public record StatusChanged(long shopId, long conversationId, ConversationStatus status) {
}
