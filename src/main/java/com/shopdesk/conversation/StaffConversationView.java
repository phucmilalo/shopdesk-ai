package com.shopdesk.conversation;

import java.util.List;

public record StaffConversationView(
        ConversationStatus status, boolean assignedToMe, List<MessageResponse> messages) {
}
