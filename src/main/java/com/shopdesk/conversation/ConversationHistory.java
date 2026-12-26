package com.shopdesk.conversation;

import java.util.List;

public record ConversationHistory(ConversationStatus status, List<MessageResponse> messages) {
}
