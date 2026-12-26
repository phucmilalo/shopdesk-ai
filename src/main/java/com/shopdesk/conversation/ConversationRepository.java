package com.shopdesk.conversation;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Các hàm đổi trạng thái là một câu UPDATE có điều kiện và trả về số dòng đã đổi.
 * Hai request cùng lúc thì database cho đi lần lượt, request sau thấy trạng thái mới.
 */
interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByIdAndVisitorTokenHash(Long id, String visitorTokenHash);

    /** Ghi nhận khách vừa nhắn. Trả về 0 nếu hội thoại đã đóng. */
    @Modifying
    @Query("update Conversation c set c.updatedAt = :now where c.id = :id and c.status <> CLOSED")
    int touchIfOpen(long id, Instant now);

    @Modifying
    @Query("update Conversation c set c.status = WAITING, c.updatedAt = :now where c.id = :id and c.status = BOT")
    int moveFromBotToQueue(long id, Instant now);

    @Modifying
    @Query("update Conversation c set c.status = CLOSED, c.updatedAt = :now where c.id = :id and c.status <> CLOSED")
    int closeIfOpen(long id, Instant now);
}
