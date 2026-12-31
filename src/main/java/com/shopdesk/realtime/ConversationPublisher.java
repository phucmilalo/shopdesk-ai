package com.shopdesk.realtime;

import com.shopdesk.conversation.MessageSent;
import com.shopdesk.conversation.ReceiptChanged;
import com.shopdesk.conversation.StatusChanged;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Mặc định @TransactionalEventListener chạy sau khi commit, nên không bao giờ đẩy đi tin chưa được lưu. */
@Component
class ConversationPublisher {

    private final SimpMessagingTemplate messaging;

    ConversationPublisher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @TransactionalEventListener
    void on(MessageSent event) {
        publish(event.shopId(), new ConversationUpdate(event.conversationId(), null, event.message(), null));
    }

    @TransactionalEventListener
    void on(StatusChanged event) {
        publish(event.shopId(), new ConversationUpdate(event.conversationId(), event.status(), null, null));
    }

    @TransactionalEventListener
    void on(ReceiptChanged event) {
        publish(event.shopId(), new ConversationUpdate(event.conversationId(), null, null,
                new ConversationUpdate.Receipt(event.reader(), event.messageId(), event.seen())));
    }

    private void publish(long shopId, ConversationUpdate update) {
        messaging.convertAndSend(StompAccessInterceptor.CONVERSATION_TOPIC + update.conversationId(), update);
        messaging.convertAndSend(StompAccessInterceptor.SHOP_TOPIC + shopId, update);
    }
}
