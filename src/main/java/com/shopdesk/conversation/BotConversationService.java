package com.shopdesk.conversation;

import java.time.Instant;
import java.util.List;

import com.shopdesk.shop.ShopService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Phía bot. Bot không đăng nhập, nên shopId lấy từ sự kiện của hội thoại chứ không từ CurrentShop. */
@Service
public class BotConversationService {

    private static final int MAX_FAILED_ORDER_LOOKUPS = 5;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ShopService shops;
    private final ApplicationEventPublisher events;

    BotConversationService(ConversationRepository conversations, MessageRepository messages, ShopService shops,
            ApplicationEventPublisher events) {
        this.conversations = conversations;
        this.messages = messages;
        this.shops = shops;
        this.events = events;
    }

    /** Mọi tin, tin cũ đứng trước. Rỗng nếu bot không phụ trách hội thoại này. */
    @Transactional(readOnly = true)
    public List<MessageResponse> history(long shopId, long id) {
        if (!conversations.existsByIdAndShopIdAndStatus(id, shopId, ConversationStatus.BOT)) {
            return List.of();
        }
        return messages.findByConversationIdOrderById(id).stream().map(MessageResponse::from).toList();
    }

    /** Gọi ngay trước khi nhờ AI. Trả về false nếu shop đã tắt bot hoặc hết lượt hôm nay. */
    public boolean tryUseAiReply(long shopId) {
        return shops.tryUseAiReply(shopId, Instant.now());
    }

    /** Chỉ dành cho phần xử lý nền lúc khởi động, nên lấy của mọi shop. */
    @Transactional(readOnly = true)
    public List<UnansweredConversation> unanswered() {
        return conversations.findUnansweredByBot();
    }

    /**
     * Bỏ câu trả lời nếu trong lúc bot soạn, nhân viên đã nhận, khách đã kết thúc hoặc khách nhắn thêm sau
     * lastSeenId. Câu UPDATE khóa dòng hội thoại như lúc khách gửi tin, nên tin của khách không thể chen vào giữa.
     */
    @Transactional
    public void reply(long shopId, long id, long lastSeenId, String content, List<String> sources) {
        if (conversations.touchIfWithBot(id, shopId, Instant.now()) == 1
                && !messages.existsByConversationIdAndIdGreaterThan(id, lastSeenId)) {
            Message message = messages.save(new Message(id, SenderType.BOT, content, sources));
            events.publishEvent(new MessageSent(shopId, id, MessageResponse.from(message)));
        }
    }

    @Transactional
    public void handOff(long shopId, long id) {
        if (conversations.moveFromBotToQueue(id, shopId, Instant.now()) == 1) {
            events.publishEvent(new StatusChanged(shopId, id, ConversationStatus.WAITING));
        }
    }

    @Transactional(readOnly = true)
    public List<String> customerMessagesNewestFirst(long shopId, long id) {
        return messages.findCustomerContentsNewestFirst(shopId, id);
    }

    /**
     * Tính trước là một lần sai, tra đúng thì trừ lại. Câu UPDATE khóa dòng hội thoại tới hết transaction,
     * nên nhiều lần tra cùng lúc cũng không vượt giới hạn. Trả về false nếu đã bị khóa.
     */
    @Transactional
    public boolean startOrderLookup(long shopId, long id) {
        return conversations.addFailedOrderLookup(id, shopId, MAX_FAILED_ORDER_LOOKUPS) == 1;
    }

    /** Phải gọi trong cùng transaction với startOrderLookup. */
    @Transactional
    public void orderLookupSucceeded(long shopId, long id) {
        conversations.removeFailedOrderLookup(id, shopId);
    }
}
