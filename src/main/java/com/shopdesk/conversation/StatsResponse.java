package com.shopdesk.conversation;

/**
 * Bốn số đầu tính trong 7 ngày. Hội thoại đang diễn ra hoặc chưa được trả lời thì không nằm trong resolvedByBot
 * lẫn handedOff, nên hai số này không nhất thiết cộng thành conversations.
 */
public record StatsResponse(long conversations, long resolvedByBot, long handedOff, long customerMessages,
        int aiRepliesToday, int aiRepliesPerDay) {
}
