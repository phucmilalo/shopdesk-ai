package com.shopdesk.conversation;

import java.time.Instant;

import com.shopdesk.common.ConflictException;
import com.shopdesk.common.CurrentShop;
import com.shopdesk.common.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Phía nhân viên và chủ shop. */
@Service
public class StaffConversationService {

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final CurrentShop currentShop;
    private final ApplicationEventPublisher events;

    StaffConversationService(
            ConversationRepository conversations, MessageRepository messages, CurrentShop currentShop,
            ApplicationEventPublisher events) {
        this.conversations = conversations;
        this.messages = messages;
        this.currentShop = currentShop;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public Page<ConversationSummary> list(ConversationStatus status, int page, int size) {
        // Hàng chờ: ai đến trước đứng trước. Danh sách khác: mới có hoạt động đứng trước.
        Sort sort = status == ConversationStatus.WAITING ? Sort.by("id") : Sort.by("updatedAt", "id").descending();
        PageRequest pageable = PageRequest.of(page, size, sort);
        long shopId = currentShop.shopId();
        return status == null
                ? conversations.findByShopId(shopId, pageable)
                : conversations.findByShopIdAndStatus(shopId, status, pageable);
    }

    @Transactional(readOnly = true)
    public StaffConversationView read(long id) {
        Conversation conversation = conversations.findByIdAndShopId(id, currentShop.shopId())
                .orElseThrow(StaffConversationService::notFound);
        return new StaffConversationView(conversation.getStatus(), conversation.isAssignedTo(currentShop.userId()),
                conversation.getCustomerReceipts(),
                messages.findByConversationIdOrderById(id).stream().map(MessageResponse::from).toList());
    }

    @Transactional
    public void claim(long id) {
        int updated = conversations.claim(id, currentShop.shopId(), currentShop.userId(), Instant.now());
        requireUpdated(updated, id, "Hội thoại đã có người nhận hoặc đã kết thúc");
        events.publishEvent(new StatusChanged(currentShop.shopId(), id, ConversationStatus.ASSIGNED));
    }

    @Transactional
    public MessageResponse send(long id, String content) {
        int updated = conversations.touchIfAssignedTo(id, currentShop.shopId(), currentShop.userId(), Instant.now());
        requireUpdated(updated, id, "Bạn không phụ trách hội thoại này hoặc hội thoại đã kết thúc");
        MessageResponse message = MessageResponse.from(messages.save(new Message(id, SenderType.AGENT, content)));
        events.publishEvent(new MessageSent(currentShop.shopId(), id, message));
        return message;
    }

    /** Màn hình của một nhân viên vừa tải hoặc vừa nhận tin mới, nên mọi tin của khách coi như đã tới shop. */
    @Transactional
    public void markDelivered() {
        long shopId = currentShop.shopId();
        for (UndeliveredConversation waiting : conversations.findUndeliveredToStaff(shopId)) {
            if (conversations.markDeliveredToStaff(waiting.id(), shopId, waiting.lastMessageId()) == 1) {
                events.publishEvent(new ReceiptChanged(
                        shopId, waiting.id(), SenderType.AGENT, waiting.lastMessageId(), false));
            }
        }
    }

    /** Ai trong shop mở ra đọc cũng tính là shop đã xem. */
    @Transactional
    public void markSeen(long id, long messageId) {
        long shopId = currentShop.shopId();
        if (!conversations.existsByIdAndShopId(id, shopId)) {
            throw notFound();
        }
        if (conversations.markSeenByStaff(id, shopId, messageId) == 1) {
            events.publishEvent(new ReceiptChanged(shopId, id, SenderType.AGENT, messageId, true));
        }
    }

    /** Ai trong shop cũng đóng được, để hội thoại không bị kẹt khi người phụ trách vắng mặt. */
    @Transactional
    public void close(long id) {
        int updated = conversations.closeIfAssigned(id, currentShop.shopId(), Instant.now());
        requireUpdated(updated, id, "Chỉ đóng được hội thoại đang có người phụ trách");
        events.publishEvent(new StatusChanged(currentShop.shopId(), id, ConversationStatus.CLOSED));
    }

    /** Không đổi được dòng nào: hoặc hội thoại không thuộc shop này (404), hoặc sai trạng thái (409). */
    private void requireUpdated(int updated, long id, String conflictMessage) {
        if (updated == 1) {
            return;
        }
        if (conversations.existsByIdAndShopId(id, currentShop.shopId())) {
            throw new ConflictException(conflictMessage);
        }
        throw notFound();
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy hội thoại");
    }
}
