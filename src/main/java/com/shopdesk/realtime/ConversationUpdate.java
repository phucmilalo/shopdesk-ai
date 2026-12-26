package com.shopdesk.realtime;

import com.shopdesk.conversation.ConversationStatus;
import com.shopdesk.conversation.MessageResponse;

/** Nội dung đẩy xuống trình duyệt: có tin mới thì message khác null, đổi trạng thái thì status khác null. */
record ConversationUpdate(long conversationId, ConversationStatus status, MessageResponse message) {
}
