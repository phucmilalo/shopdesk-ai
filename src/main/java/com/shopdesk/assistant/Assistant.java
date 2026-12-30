package com.shopdesk.assistant;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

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

    /** Hoàn tiền, khiếu nại, đòi gặp người. So với chữ đã bỏ dấu, vì khách hay gõ không dấu. */
    private static final Pattern NEEDS_AGENT = Pattern.compile(
            "hoan (lai )?tien|tra (lai )?tien( lai)? cho|tra lai tien|khieu nai"
                    + "|(gap|noi chuyen|chat) (\\w+ )?(\\w+ )?(nhan vien|nguoi that|tu van vien|chu shop|quan ly)");

    private final BotConversationService conversations;
    private final DocumentSearch documents;
    private final AnswerWriter writer;

    // shortcut: hàng chờ trong bộ nhớ, khởi động lại thì tin đang chờ không được trả lời cho tới khi khách nhắn tiếp
    private final ExecutorService workers = Executors.newFixedThreadPool(4);

    Assistant(BotConversationService conversations, DocumentSearch documents, AnswerWriter writer) {
        this.conversations = conversations;
        this.documents = documents;
        this.writer = writer;
    }

    /** Chạy sau khi commit và ở luồng riêng, nên khách gửi tin xong không phải chờ AI. */
    @TransactionalEventListener
    void on(MessageSent event) {
        if (event.message().sender() == SenderType.CUSTOMER) {
            workers.execute(() -> respond(event.shopId(), event.conversationId(), event.message().id()));
        }
    }

    @PreDestroy
    void stop() {
        workers.shutdownNow();
    }

    void respond(long shopId, long conversationId, long messageId) {
        List<MessageResponse> history = conversations.recentMessages(shopId, conversationId);
        // Rỗng: bot không còn phụ trách. Khách đã nhắn thêm: để lượt của tin mới nhất trả lời một lần cho tất cả.
        if (history.isEmpty() || history.getLast().id() != messageId) {
            return;
        }
        try {
            if (!needsAgent(history.getLast().content()) && conversations.tryUseAiReply(shopId)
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

    /** Trả về false nếu phải chuyển nhân viên. */
    private boolean reply(long shopId, long conversationId, List<MessageResponse> history) {
        List<Passage> passages = documents.search(shopId, searchText(history));
        Draft draft = writer.write(shopId, conversationId, history, passages);
        if (draft.answer() == null || draft.answer().action() == null) {
            return false;
        }
        String content = draft.answer().content();
        if (!StringUtils.hasText(content) || content.length() > MAX_ANSWER_LENGTH) {
            return false;
        }
        List<String> sources = draft.answer().action() == Action.ANSWER ? sources(draft, passages) : List.of();
        boolean allowed = switch (draft.answer().action()) {
            case ANSWER -> !sources.isEmpty();
            case ASK -> questionsInARow(history) < MAX_QUESTIONS_IN_A_ROW;
            case HANDOFF -> false;
        };
        if (allowed) {
            conversations.reply(shopId, conversationId, content, sources);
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

    private static boolean needsAgent(String message) {
        String plain = Normalizer.normalize(message.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replaceAll("\\s+", " ");
        return NEEDS_AGENT.matcher(plain).find();
    }
}
