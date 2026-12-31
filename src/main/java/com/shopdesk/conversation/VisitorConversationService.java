package com.shopdesk.conversation;

import java.time.Duration;
import java.time.Instant;

import com.shopdesk.common.ConflictException;
import com.shopdesk.common.NotFoundException;
import com.shopdesk.common.SecretToken;
import com.shopdesk.shop.Shop;
import com.shopdesk.shop.ShopService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Phía khách. Khách không có tài khoản, nên mọi việc đều cần đúng mã khách của hội thoại đó. */
@Service
public class VisitorConversationService {

    private static final int MAX_MESSAGES_PER_MINUTE = 20;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ShopService shops;
    private final ApplicationEventPublisher events;

    VisitorConversationService(ConversationRepository conversations, MessageRepository messages, ShopService shops,
            ApplicationEventPublisher events) {
        this.conversations = conversations;
        this.messages = messages;
        this.shops = shops;
        this.events = events;
    }

    @Transactional
    public StartedConversation start(String shopPublicKey) {
        Shop shop = shops.getByPublicKey(shopPublicKey);
        String token = SecretToken.generate();
        ConversationStatus status = shop.isBotEnabled() ? ConversationStatus.BOT : ConversationStatus.WAITING;
        Conversation conversation = conversations.save(
                new Conversation(shop.getId(), SecretToken.hash(token), status));
        events.publishEvent(new StatusChanged(shop.getId(), conversation.getId(), status));
        return new StartedConversation(conversation.getId(), token, status);
    }

    @Transactional(readOnly = true)
    public boolean hasAccess(long id, String visitorToken) {
        return conversations.findByIdAndVisitorTokenHash(id, SecretToken.hash(visitorToken)).isPresent();
    }

    @Transactional(readOnly = true)
    public ConversationHistory read(long id, String visitorToken) {
        Conversation conversation = find(id, visitorToken);
        return new ConversationHistory(conversation.getStatus(), conversation.getStaffReceipts(),
                messages.findByConversationIdOrderById(id).stream().map(MessageResponse::from).toList());
    }

    @Transactional
    public MessageResponse send(long id, String visitorToken, String content) {
        long shopId = find(id, visitorToken).getShopId();
        Instant now = Instant.now();
        // UPDATE trước rồi mới đếm: nó khóa dòng hội thoại, nên nhiều tin gửi cùng lúc cũng không vượt giới hạn
        if (conversations.touchIfOpen(id, now) == 0) {
            throw closed();
        }
        long recent = messages.countByConversationIdAndSenderTypeAndCreatedAtAfter(
                id, SenderType.CUSTOMER, now.minus(Duration.ofMinutes(1)));
        if (recent >= MAX_MESSAGES_PER_MINUTE) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Bạn gửi quá nhanh, hãy đợi một phút");
        }
        MessageResponse message = MessageResponse.from(messages.save(new Message(id, SenderType.CUSTOMER, content)));
        events.publishEvent(new MessageSent(shopId, id, message));
        return message;
    }

    /** Trang chat của khách đã nhận, hoặc khách đã xem, mọi tin tới messageId. */
    @Transactional
    public void acknowledge(long id, String visitorToken, long messageId, boolean seen) {
        long shopId = find(id, visitorToken).getShopId();
        int updated = seen ? conversations.markSeenByCustomer(id, messageId)
                : conversations.markDeliveredToCustomer(id, messageId);
        if (updated == 1) {
            events.publishEvent(new ReceiptChanged(shopId, id, SenderType.CUSTOMER, messageId, seen));
        }
    }

    @Transactional
    public void requestAgent(long id, String visitorToken) {
        Conversation conversation = find(id, visitorToken);
        if (conversation.getStatus() == ConversationStatus.CLOSED) {
            throw closed();
        }
        // Đang chờ hoặc đã có nhân viên thì câu UPDATE không đổi gì
        if (conversations.moveFromBotToQueue(id, conversation.getShopId(), Instant.now()) == 1) {
            events.publishEvent(new StatusChanged(conversation.getShopId(), id, ConversationStatus.WAITING));
        }
    }

    @Transactional
    public void close(long id, String visitorToken) {
        long shopId = find(id, visitorToken).getShopId();
        if (conversations.closeIfOpen(id, Instant.now()) == 1) {
            events.publishEvent(new StatusChanged(shopId, id, ConversationStatus.CLOSED));
        }
    }

    private Conversation find(long id, String visitorToken) {
        return conversations.findByIdAndVisitorTokenHash(id, SecretToken.hash(visitorToken))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hội thoại"));
    }

    private static ConflictException closed() {
        return new ConflictException("Hội thoại đã kết thúc");
    }
}
