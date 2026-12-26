package com.shopdesk.conversation;

/** Sự kiện: có tin nhắn mới. Module khác lắng nghe sau khi commit, conversation không biết ai đang nghe. */
public record MessageSent(long shopId, long conversationId, MessageResponse message) {
}
