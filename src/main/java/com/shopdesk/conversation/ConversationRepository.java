package com.shopdesk.conversation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Các hàm đổi trạng thái là một câu UPDATE có điều kiện và trả về số dòng đã đổi.
 * Hai request cùng lúc thì database cho đi lần lượt, request sau thấy trạng thái mới.
 */
interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByIdAndVisitorTokenHash(Long id, String visitorTokenHash);

    Optional<Conversation> findByIdAndShopId(Long id, Long shopId);

    boolean existsByIdAndShopId(Long id, Long shopId);

    boolean existsByIdAndShopIdAndStatus(Long id, Long shopId, ConversationStatus status);

    Page<ConversationSummary> findByShopId(Long shopId, Pageable pageable);

    Page<ConversationSummary> findByShopIdAndStatus(Long shopId, ConversationStatus status, Pageable pageable);

    /** Hội thoại bot phụ trách mà tin cuối là của khách. */
    @Query("""
            select new com.shopdesk.conversation.UnansweredConversation(c.shopId, c.id)
            from Conversation c join Message m on m.conversationId = c.id
            where c.status = BOT and m.senderType = CUSTOMER
            and m.id = (select max(latest.id) from Message latest where latest.conversationId = c.id)
            order by m.id
            """)
    List<UnansweredConversation> findUnansweredByBot();

    /** Ghi nhận khách vừa nhắn. Trả về 0 nếu hội thoại đã đóng. */
    @Modifying
    @Query("update Conversation c set c.updatedAt = :now where c.id = :id and c.status <> CLOSED")
    int touchIfOpen(long id, Instant now);

    /** Trả về 0 nếu bot không còn phụ trách, ví dụ nhân viên vừa nhận. */
    @Modifying
    @Query("""
            update Conversation c set c.updatedAt = :now
            where c.id = :id and c.shopId = :shopId and c.status = BOT
            """)
    int touchIfWithBot(long id, long shopId, Instant now);

    @Modifying
    @Query("""
            update Conversation c set c.status = WAITING, c.handedOff = true, c.updatedAt = :now
            where c.id = :id and c.shopId = :shopId and c.status = BOT
            """)
    int moveFromBotToQueue(long id, long shopId, Instant now);

    @Modifying
    @Query("update Conversation c set c.status = CLOSED, c.updatedAt = :now where c.id = :id and c.status <> CLOSED")
    int closeIfOpen(long id, Instant now);

    /** Hai nhân viên cùng nhận thì chỉ một người được 1, người kia được 0. */
    @Modifying
    @Query("""
            update Conversation c set c.status = ASSIGNED, c.assignedTo = :userId, c.handedOff = true,
                c.updatedAt = :now
            where c.id = :id and c.shopId = :shopId and c.status in (BOT, WAITING)
            """)
    int claim(long id, long shopId, long userId, Instant now);

    /** Trả về 0 nếu hội thoại không do người này phụ trách, hoặc đã đóng. */
    @Modifying
    @Query("""
            update Conversation c set c.updatedAt = :now
            where c.id = :id and c.shopId = :shopId and c.status = ASSIGNED and c.assignedTo = :userId
            """)
    int touchIfAssignedTo(long id, long shopId, long userId, Instant now);

    @Modifying
    @Query("""
            update Conversation c set c.status = CLOSED, c.updatedAt = :now
            where c.id = :id and c.shopId = :shopId and c.status = ASSIGNED
            """)
    int closeIfAssigned(long id, long shopId, Instant now);

    /** Trả về 0 nếu đã sai đủ số lần cho phép. */
    @Modifying
    @Query("""
            update Conversation c set c.failedOrderLookups = c.failedOrderLookups + 1
            where c.id = :id and c.shopId = :shopId and c.failedOrderLookups < :limit
            """)
    int addFailedOrderLookup(long id, long shopId, int limit);

    @Modifying
    @Query("""
            update Conversation c set c.failedOrderLookups = c.failedOrderLookups - 1
            where c.id = :id and c.shopId = :shopId
            """)
    int removeFailedOrderLookup(long id, long shopId);

    interface Counts {

        long getConversations();

        long getResolvedByBot();

        long getHandedOff();
    }

    /**
     * Chỉ tính hội thoại có tin của khách, để người mở trang rồi đi không làm sai tỷ lệ.
     * Khách ít khi bấm kết thúc, nên bot trả lời xong mà khách im lặng từ quietSince cũng là xử lý xong.
     */
    @Query("""
            select count(*) as conversations,
                count(*) filter (where c.handedOff) as handedOff,
                count(*) filter (where not c.handedOff and (c.status = CLOSED or c.updatedAt <= :quietSince)
                    and exists (select 1 from Message m where m.conversationId = c.id and m.senderType = BOT)
                ) as resolvedByBot
            from Conversation c
            where c.shopId = :shopId and c.createdAt >= :from
                and exists (select 1 from Message m where m.conversationId = c.id and m.senderType = CUSTOMER)
            """)
    Counts countSince(long shopId, Instant from, Instant quietSince);
}
