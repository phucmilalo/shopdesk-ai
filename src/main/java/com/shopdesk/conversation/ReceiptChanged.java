package com.shopdesk.conversation;

/** Sự kiện: reader (CUSTOMER hoặc AGENT) vừa nhận, hoặc vừa xem, mọi tin tới messageId. */
public record ReceiptChanged(long shopId, long conversationId, SenderType reader, long messageId, boolean seen) {
}
