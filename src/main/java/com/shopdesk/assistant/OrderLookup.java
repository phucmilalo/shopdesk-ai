package com.shopdesk.assistant;

import java.time.Instant;
import java.util.Optional;

import com.shopdesk.conversation.BotConversationService;
import com.shopdesk.order.OrderResponse;
import com.shopdesk.order.OrderService;
import com.shopdesk.order.OrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Bot tra đơn cho khách. LLM chỉ đưa ra mã đơn; số điện thoại do code lấy từ tin nhắn,
 * nên LLM không cần thấy số và cũng không tự bịa ra số được.
 */
@Service
class OrderLookup {

    enum Outcome { FOUND, NOT_FOUND, MISSING_INFO, LOCKED }

    /** Không có số điện thoại, vì kết quả này sẽ được gửi cho LLM. */
    record Result(Outcome outcome, OrderStatus status, Instant updatedAt) {

        private static Result of(Outcome outcome) {
            return new Result(outcome, null, null);
        }
    }

    private final BotConversationService conversations;
    private final OrderService orders;

    OrderLookup(BotConversationService conversations, OrderService orders) {
        this.conversations = conversations;
        this.orders = orders;
    }

    @Transactional
    public Result find(long shopId, long conversationId, String code) {
        // Chỉ thử số nhắn gần nhất. Nếu thử mọi số thì dán 50 số vào một tin là dò được 50 lần mà chỉ tính một.
        Optional<String> phone = conversations.customerMessagesNewestFirst(shopId, conversationId).stream()
                .flatMap(message -> PhoneNumbers.findLast(message).stream())
                .findFirst();
        if (phone.isEmpty() || !StringUtils.hasText(code)) {
            return Result.of(Outcome.MISSING_INFO);
        }
        if (!conversations.startOrderLookup(shopId, conversationId)) {
            return Result.of(Outcome.LOCKED);
        }
        Optional<OrderResponse> order = orders.find(shopId, code, phone.get().replaceAll("\\D", ""));
        if (order.isEmpty()) {
            // Sai mã, sai số hay đơn của shop khác đều trả lời như nhau, để người dò không biết sai phần nào
            return Result.of(Outcome.NOT_FOUND);
        }
        conversations.orderLookupSucceeded(shopId, conversationId);
        return new Result(Outcome.FOUND, order.get().status(), order.get().updatedAt());
    }
}
