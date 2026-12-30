package com.shopdesk.assistant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.genai.errors.ApiException;
import com.shopdesk.assistant.AnswerWriter.Action;
import com.shopdesk.assistant.AnswerWriter.Draft;
import com.shopdesk.conversation.BotConversationService;
import com.shopdesk.conversation.MessageResponse;
import com.shopdesk.conversation.MessageSent;
import com.shopdesk.conversation.SenderType;
import com.shopdesk.knowledge.DocumentSearch;
import com.shopdesk.knowledge.DocumentSearch.Passage;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

/**
 * Bot trả lời khách. LLM chỉ đề xuất; class này quyết định gửi câu trả lời hay chuyển nhân viên,
 * nên khách có lừa được LLM thì các quy tắc vẫn giữ.
 */
@Component
class Assistant {

    private static final Logger log = LoggerFactory.getLogger(Assistant.class);

    private static final int MAX_QUESTIONS_IN_A_ROW = 2;
    private static final int MAX_ANSWER_LENGTH = 4000; // bằng độ dài cột messages.content

    private final BotConversationService conversations;
    private final DocumentSearch documents;
    private final AnswerWriter writer;

    // shortcut: mọi shop dùng chung 4 luồng, tăng lên khi khách phải chờ lâu và gói Gemini cho gọi nhiều hơn
    private final ExecutorService workers = Executors.newFixedThreadPool(4);

    /**
     * Hội thoại đang có lượt chờ hoặc đang chạy, nên mỗi hội thoại chỉ chiếm một luồng.
     * Giá trị là true nếu khách nhắn thêm từ lúc lượt đó bắt đầu đọc tin.
     */
    private final Map<Long, Boolean> turns = new ConcurrentHashMap<>();

    Assistant(BotConversationService conversations, DocumentSearch documents, AnswerWriter writer) {
        this.conversations = conversations;
        this.documents = documents;
        this.writer = writer;
    }

    /** Chạy sau khi commit và ở luồng riêng, nên khách gửi tin xong không phải chờ AI. */
    @TransactionalEventListener
    void on(MessageSent event) {
        if (event.message().sender() == SenderType.CUSTOMER) {
            schedule(event.shopId(), event.conversationId());
        }
    }

    /** Hàng chờ nằm trong bộ nhớ, nên tin chưa trả lời lúc tắt máy phải được xếp lại. */
    @EventListener(ApplicationReadyEvent.class)
    void resumeUnanswered() {
        conversations.unanswered().forEach(conversation -> schedule(conversation.shopId(), conversation.id()));
    }

    private void schedule(long shopId, long conversationId) {
        if (turns.put(conversationId, true) == null) {
            workers.execute(() -> takeTurn(shopId, conversationId));
        }
    }

    private void takeTurn(long shopId, long conversationId) {
        turns.put(conversationId, false); // phải đứng trước lúc đọc tin, để tin tới sau đó luôn được xếp thêm một lượt
        try {
            respond(shopId, conversationId);
        } finally {
            if (!turns.remove(conversationId, false)) {
                workers.execute(() -> takeTurn(shopId, conversationId)); // về cuối hàng, nhường khách khác
            }
        }
    }

    @PreDestroy
    void stop() {
        workers.shutdownNow();
    }

    void respond(long shopId, long conversationId) {
        List<MessageResponse> history = conversations.history(shopId, conversationId);
        // Rỗng: bot không còn phụ trách. Tin cuối là của bot: mọi tin của khách đã được trả lời.
        if (history.isEmpty() || history.getLast().sender() != SenderType.CUSTOMER) {
            return;
        }
        try {
            if (!needsAgent(history) && conversations.tryUseAiReply(shopId)
                    && reply(shopId, conversationId, history)) {
                return;
            }
        } catch (RuntimeException e) {
            // Không ghi nội dung lỗi, vì nó có thể chứa tin nhắn của khách
            Throwable cause = NestedExceptionUtils.getMostSpecificCause(e);
            log.warn("Bot không trả lời được hội thoại {}: {} {}", conversationId, cause.getClass().getSimpleName(),
                    cause instanceof ApiException api ? api.code() : "");
        }
        conversations.handOff(shopId, conversationId);
    }

    /** Trả về false nếu bot chủ ý chuyển nhân viên. Chuyển vì lỗi thì ném exception, để nơi gọi ghi log. */
    private boolean reply(long shopId, long conversationId, List<MessageResponse> history) {
        List<Passage> passages = documents.search(shopId, searchText(history));
        Draft draft = writer.write(shopId, conversationId, history, passages);
        if (draft.answer() == null || draft.answer().action() == null) {
            throw new IllegalStateException("LLM trả lời thiếu action");
        }
        if (draft.answer().action() == Action.HANDOFF) {
            return false;
        }
        String content = draft.answer().content();
        if (!StringUtils.hasText(content) || content.length() > MAX_ANSWER_LENGTH) {
            throw new IllegalStateException("LLM trả lời rỗng hoặc quá dài");
        }
        List<String> sources = draft.answer().action() == Action.ANSWER ? sources(draft, passages) : List.of();
        boolean allowed = switch (draft.answer().action()) {
            case ANSWER -> !sources.isEmpty();
            case ASK -> questionsInARow(history) < MAX_QUESTIONS_IN_A_ROW;
            case HANDOFF -> false;
        };
        if (allowed) {
            conversations.reply(shopId, conversationId, history.getLast().id(), content, sources);
        }
        return allowed;
    }

    /** Chỉ tính nguồn có thật: đoạn đã đưa cho LLM, hoặc đơn đã tra thành công. */
    private static List<String> sources(Draft draft, List<Passage> passages) {
        List<Integer> cited = draft.answer().sources() == null ? List.of() : draft.answer().sources();
        List<String> sources = new ArrayList<>(cited.stream()
                .filter(number -> number != null && number >= 1 && number <= passages.size())
                .map(number -> passages.get(number - 1).title())
                .distinct()
                .toList());
        draft.foundOrders().forEach(code -> sources.add("Đơn hàng " + code));
        return sources;
    }

    /** Câu trả lời luôn có nguồn, nên tin của bot không có nguồn là câu hỏi thêm. */
    private static long questionsInARow(List<MessageResponse> history) {
        return history.reversed().stream()
                .filter(message -> message.sender() == SenderType.BOT)
                .takeWhile(message -> message.sources().isEmpty())
                .count();
    }

    /** Hai tin gần nhất của khách, vì câu hỏi nối tiếp như "còn size L thì sao" đứng một mình thì không đủ nghĩa. */
    private static String searchText(List<MessageResponse> history) {
        List<String> latest = new ArrayList<>(history.reversed().stream()
                .filter(message -> message.sender() == SenderType.CUSTOMER)
                .limit(2)
                .map(message -> PhoneNumbers.mask(message.content()))
                .toList());
        Collections.reverse(latest);
        return String.join("\n", latest);
    }

    /** Xét mọi tin chưa được trả lời, vì khách hay nhắn "hoàn tiền cho mình" rồi thêm "alo". */
    private static boolean needsAgent(List<MessageResponse> history) {
        return history.reversed().stream()
                .takeWhile(message -> message.sender() == SenderType.CUSTOMER)
                .anyMatch(message -> AgentRequest.isIn(message.content()));
    }
}
