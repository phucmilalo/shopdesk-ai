package com.shopdesk.conversation;

import java.time.Duration;
import java.time.Instant;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.conversation.ConversationRepository.Counts;
import com.shopdesk.shop.ShopService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatsService {

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ShopService shops;
    private final CurrentShop currentShop;

    StatsService(ConversationRepository conversations, MessageRepository messages, ShopService shops,
            CurrentShop currentShop) {
        this.conversations = conversations;
        this.messages = messages;
        this.shops = shops;
        this.currentShop = currentShop;
    }

    /** 7 ngày theo lịch Việt Nam, tính cả hôm nay. */
    @Transactional(readOnly = true)
    public StatsResponse lastSevenDays() {
        long shopId = currentShop.shopId();
        Instant now = Instant.now();
        Instant from = now.atZone(ShopService.VIETNAM).toLocalDate().minusDays(6)
                .atStartOfDay(ShopService.VIETNAM).toInstant();
        Counts counts = conversations.countSince(shopId, from, now.minus(Duration.ofHours(1)));
        return new StatsResponse(counts.getConversations(), counts.getResolvedByBot(), counts.getHandedOff(),
                messages.countFromCustomersSince(shopId, from),
                shops.aiRepliesUsed(shopId, now), ShopService.MAX_AI_REPLIES_PER_DAY);
    }
}
