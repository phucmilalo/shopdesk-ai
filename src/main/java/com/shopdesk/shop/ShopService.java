package com.shopdesk.shop;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopService {

    public static final int MAX_AI_REPLIES_PER_DAY = 200; // index.html cũng ghi số này cho chủ shop biết
    public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ShopRepository shops;
    private final CurrentShop currentShop;

    ShopService(ShopRepository shops, CurrentShop currentShop) {
        this.shops = shops;
        this.currentShop = currentShop;
    }

    @Transactional
    public Shop create(String name) {
        return shops.save(new Shop(name.strip(), UUID.randomUUID().toString()));
    }

    public Shop getByPublicKey(String publicKey) {
        return shops.findByPublicKey(publicKey).orElseThrow(() -> new NotFoundException("Không tìm thấy shop"));
    }

    public Shop getCurrent() {
        return shops.findById(currentShop.shopId()).orElseThrow();
    }

    @Transactional
    public void setBotEnabled(boolean enabled) {
        getCurrent().setBotEnabled(enabled);
    }

    /**
     * Tính một lượt AI trả lời, trả về false nếu shop đang tắt bot hoặc đã hết lượt trong ngày.
     * Một lượt là một lần bot nhờ AI soạn câu trả lời cho một tin của khách, không phải một lần gọi Gemini:
     * lượt có tra đơn gọi Gemini từ 2 lần trở lên.
     */
    @Transactional
    public boolean tryUseAiReply(long shopId, Instant now) {
        return shops.useAiReply(shopId, now.atZone(VIETNAM).toLocalDate(), MAX_AI_REPLIES_PER_DAY) == 1;
    }

    /** Số lượt AI shop đã dùng trong ngày chứa now, theo giờ Việt Nam. */
    public int aiRepliesUsed(long shopId, Instant now) {
        return shops.findAiRepliesUsed(shopId, now.atZone(VIETNAM).toLocalDate()).orElse(0);
    }
}
