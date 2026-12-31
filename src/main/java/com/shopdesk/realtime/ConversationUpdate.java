package com.shopdesk.realtime;

import com.shopdesk.conversation.ConversationStatus;
import com.shopdesk.conversation.MessageResponse;
import com.shopdesk.conversation.SenderType;

/** Nội dung đẩy xuống trình duyệt. Mỗi lần chỉ một trong ba phần status, message, receipt khác null. */
record ConversationUpdate(long conversationId, ConversationStatus status, MessageResponse message, Receipt receipt) {

    /** reader đã nhận, hoặc đã xem, mọi tin tới messageId. */
    record Receipt(SenderType reader, long messageId, boolean seen) {
    }
}
