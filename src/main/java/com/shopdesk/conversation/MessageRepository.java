package com.shopdesk.conversation;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findByConversationIdOrderById(Long conversationId);

    long countByConversationIdAndSenderTypeAndCreatedAtAfter(Long conversationId, SenderType senderType, Instant after);
}
