package com.shopdesk.conversation;

/** Hội thoại có tin của khách mà bot chưa trả lời. */
public record UnansweredConversation(long shopId, long id) {
}
