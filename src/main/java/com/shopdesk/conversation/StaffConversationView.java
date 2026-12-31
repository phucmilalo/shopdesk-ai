package com.shopdesk.conversation;

import java.util.List;

/** receipts: khách đã nhận, đã xem tin của shop tới đâu. */
public record StaffConversationView(
        ConversationStatus status, boolean assignedToMe, Receipts receipts, List<MessageResponse> messages) {
}
