package com.shopdesk.shop;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ShopRepository extends JpaRepository<Shop, Long> {

    Optional<Shop> findByPublicKey(String publicKey);

    /**
     * Trả về 0 nếu shop đang tắt bot hoặc đã hết lượt. Kiểm tra và cộng trong cùng một câu lệnh, nên nhiều tin
     * tới cùng lúc cũng không vượt giới hạn.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO ai_replies (shop_id, day, used)
            SELECT id, :day, 1 FROM shops WHERE id = :shopId AND bot_enabled
            ON CONFLICT (shop_id, day) DO UPDATE SET used = ai_replies.used + 1 WHERE ai_replies.used < :limit
            """)
    int useAiReply(long shopId, LocalDate day, int limit);

    @Query(nativeQuery = true, value = "SELECT used FROM ai_replies WHERE shop_id = :shopId AND day = :day")
    Optional<Integer> findAiRepliesUsed(long shopId, LocalDate day);
}
