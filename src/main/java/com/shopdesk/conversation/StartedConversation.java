package com.shopdesk.conversation;

/** visitorToken chỉ trả về một lần này. Trang chat phải giữ lại để đọc và gửi tin tiếp. */
public record StartedConversation(long id, String visitorToken, String shopName, ConversationStatus status) {
}
