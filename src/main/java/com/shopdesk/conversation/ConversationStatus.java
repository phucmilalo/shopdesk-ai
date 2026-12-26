package com.shopdesk.conversation;

public enum ConversationStatus {
    /** Bot đang trả lời. */
    BOT,
    /** Đang chờ nhân viên. */
    WAITING,
    /** Một nhân viên đã nhận. */
    ASSIGNED,
    CLOSED
}
