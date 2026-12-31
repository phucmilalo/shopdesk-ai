package com.shopdesk.conversation;

import java.util.List;

/** receipts: phía shop đã nhận, đã xem tin của khách tới đâu. */
public record ConversationHistory(ConversationStatus status, Receipts receipts, List<MessageResponse> messages) {
}
