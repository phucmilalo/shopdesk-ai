package com.shopdesk.conversation;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Phía bot. Bot không đăng nhập, nên shopId lấy từ sự kiện của hội thoại chứ không từ CurrentShop. */
@Service
public class BotConversationService {

    private static final int MAX_FAILED_ORDER_LOOKUPS = 5;

    private final ConversationRepository conversations;
    private final MessageRepository messages;

    BotConversationService(ConversationRepository conversations, MessageRepository messages) {
        this.conversations = conversations;
        this.messages = messages;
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
