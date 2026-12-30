package com.shopdesk.conversation;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findByConversationIdOrderById(Long conversationId);

    boolean existsByConversationIdAndIdGreaterThan(Long conversationId, Long id);

    long countByConversationIdAndSenderTypeAndCreatedAtAfter(Long conversationId, SenderType senderType, Instant after);

    @Query("""
            select count(*) from Message m join Conversation c on c.id = m.conversationId
            where c.shopId = :shopId and m.senderType = CUSTOMER and m.createdAt >= :from
            """)
    long countFromCustomersSince(long shopId, Instant from);

    @Query("""
            select m.content from Message m join Conversation c on c.id = m.conversationId
            where c.id = :conversationId and c.shopId = :shopId and m.senderType = CUSTOMER
            order by m.id desc
            """)
    List<String> findCustomerContentsNewestFirst(long shopId, long conversationId);
}
