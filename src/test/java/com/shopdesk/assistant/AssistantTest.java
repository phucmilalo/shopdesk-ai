package com.shopdesk.assistant;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.shopdesk.assistant.AnswerWriter.Action;
import com.shopdesk.assistant.AnswerWriter.Answer;
import com.shopdesk.conversation.BotConversationService;
import com.shopdesk.conversation.MessageResponse;
import com.shopdesk.conversation.SenderType;
import com.shopdesk.knowledge.DocumentSearch;
import com.shopdesk.knowledge.DocumentSearch.Passage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Các quy tắc mà code Java phải giữ, dù LLM trả lời thế nào. */
class AssistantTest {

    static final long SHOP = 1;
    static final long CONVERSATION = 2;

    final BotConversationService conversations = mock();
    final DocumentSearch search = mock();
    final AnswerWriter writer = mock();
    final Assistant assistant = new Assistant(conversations, search, writer);

    @Test
    void answersWithTheTitlesOfTheSourcesItUsed() {
        llmSays(new Answer(Action.ANSWER, "Đổi trong 7 ngày", List.of(1)));

        customerAsks("Đổi hàng được không?");

        verify(conversations).reply(SHOP, CONVERSATION, 1, "Đổi trong 7 ngày", List.of("Đổi trả"));
    }

    @Test
    void answerWithoutAnyRealSourceGoesToAnAgent() {
        for (List<Integer> sources : Stream.of(List.<Integer>of(), List.of(0, 3, -1)).toList()) {
            llmSays(new Answer(Action.ANSWER, "Tôi đoán là được", sources));
            customerAsks("Đổi hàng được không?");
        }

        verifyHandedOff(2);
    }

    @Test
    void answerWithoutASourceListGoesToAnAgent() {
        llmSays(new Answer(Action.ANSWER, "Tôi đoán là được", null));

        customerAsks("Đổi hàng được không?");

        verifyHandedOff(1);
    }

    @Test
    void incompleteAnswersGoToAnAgent() {
        for (Answer answer : new Answer[] {null, new Answer(null, "Chào bạn", List.of(1)),
                new Answer(Action.ANSWER, " ", List.of(1)), new Answer(Action.ASK, null, List.of()),
                new Answer(Action.ANSWER, "a".repeat(4001), List.of(1))}) {
            llmSays(answer);
            customerAsks("Đổi hàng được không?");
        }

        verifyHandedOff(5);
    }

    @Test
    void asksAtMostTwiceInARow() {
        llmSays(new Answer(Action.ASK, "Bạn cho mình mã đơn nhé?", List.of()));

        assistantSees(customer(1, "Đơn của mình đâu"), bot(2), customer(3, "Đơn hôm qua"));
        assistant.respond(SHOP, CONVERSATION);
        verify(conversations).reply(SHOP, CONVERSATION, 3, "Bạn cho mình mã đơn nhé?", List.of());

        assistantSees(customer(1, "Đơn của mình đâu"), bot(2), customer(3, "Đơn hôm qua"), bot(4), customer(5, "Áo"));
        assistant.respond(SHOP, CONVERSATION);
        verify(conversations).handOff(SHOP, CONVERSATION);
    }

    @Test
    void anAnswerInBetweenResetsTheAskCount() {
        llmSays(new Answer(Action.ASK, "Mã đơn nào ạ?", List.of()));
        assistantSees(customer(1, "A"), bot(2), customer(3, "B"), bot(4, "Đổi trả"), customer(5, "C"), bot(6),
                customer(7, "D"));

        assistant.respond(SHOP, CONVERSATION);

        verify(conversations).reply(SHOP, CONVERSATION, 7, "Mã đơn nào ạ?", List.of());
    }

    @Test
    void refundRequestIsNotMissedWhenMoreMessagesFollow() {
        llmSays(new Answer(Action.ANSWER, "Chào bạn", List.of(1)));

        assistantSees(customer(1, "Còn áo không"), bot(2, "Áo"), customer(3, "Tôi muốn hoàn tiền"), customer(4, "alo"));
        assistant.respond(SHOP, CONVERSATION);

        verifyHandedOff(1);
        verifyNoInteractions(search, writer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Tôi muốn HOÀN TIỀN", "cho minh hoan tien", "trả lại tiền cho tôi", "Tôi sẽ khiếu nại",
            "cho mình gặp nhân viên", "nói chuyện với người thật đi", "gap chu shop",
            // Đòi gặp người
            "cho mình gặp nv", "gặp người được không", "Cho tôi nói chuyện với người", "cho gặp tư vấn",
            "chuyển cho nhân viên đi", "kết nối nhân viên giúp mình", "Tôi cần nhân viên hỗ trợ", "liên hệ nhân viên",
            "nhắn tin với nhân viên", "trao đổi với nhân viên", "tư vấn viên đâu", "cho gặp admin", "người thật đâu",
            "gặp trực tiếp một nhân viên", "gặp chủ cửa hàng", "gặp bạn nhân viên tư vấn", "có nhân viên nào không",
            "Có ai ở đó không", "không muốn nói chuyện với bot",
            // Đòi tiền, khiếu nại
            "hoàn lại toàn bộ tiền cho tôi", "hoàn lại cho tôi tiền", "hoàn trả tiền cho mình", "hoàn cọc",
            "trả tôi tiền", "trả tiền lại đây", "tra tien lai cho toi", "trả lại tôi tiền", "trả tiền cho tôi",
            "lấy lại tiền", "refund cho mình", "đòi bồi thường", "trả hàng hoàn tiền", "khiếu lại",
            "shop lừa đảo, tôi báo công an", "Chính sách hoàn tiền thế nào?"})
    void refundsComplaintsAndRequestsForAPersonNeverReachTheLlm(String message) {
        customerAsks(message);

        verifyHandedOff(1);
        verifyNoInteractions(search, writer);
        verify(conversations, never()).tryUseAiReply(anyLong());
    }

    @Test
    void noAiReplyLeftGoesToAnAgentWithoutCallingAi() {
        assistantSees(customer(1, "Đổi hàng được không?"));
        when(conversations.tryUseAiReply(SHOP)).thenReturn(false);

        assistant.respond(SHOP, CONVERSATION);

        verifyHandedOff(1);
        verifyNoInteractions(search, writer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mình trả tiền cho shipper được không?", "Nhận hàng rồi trả tiền cho shop hả?",
            "Trả tiền cho đơn này bằng thẻ được không", "Sao tôi gặp lỗi khi nhân viên quét mã",
            "Chị trả tiền cho em shipper nhé", "Áo này gặp nước có phai không", "Shop có đổi trả không",
            "Shop có nhân viên giao hàng không", "Cần tư vấn size áo", "Có ai mặc size L chưa",
            "Mình hoàn toàn chưa trả tiền", "Trả lại hàng thì mất tiền ship không",
            // Bỏ dấu đi thì giống "bồi thường", "lừa đảo", "đền tiền", "công an"
            "Kem này bôi thường xuyên được không", "Có áo lụa đào không", "Giao đến tiện không", "Cộng anh 2 cái"})
    void ordinaryQuestionsAreLeftToTheBot(String message) {
        llmSays(new Answer(Action.ANSWER, "Dạ được", List.of(1)));

        customerAsks(message);

        verify(conversations, never()).handOff(anyLong(), anyLong());
    }

    @Test
    void failingLlmGoesToAnAgent() {
        when(writer.write(anyLong(), anyLong(), any(), any())).thenThrow(new IllegalStateException("Gemini lỗi"));

        customerAsks("Đổi hàng được không?");

        verifyHandedOff(1);
    }

    /** Bộ đo chất lượng dựa vào dòng WARN để tách "chuyển vì lỗi" khỏi "bot chủ ý chuyển". */
    @Test
    void onlyFailuresAreLoggedAndWithoutTheChat() {
        List<String> warnings = warningsWhile(() -> {
            for (Answer broken : new Answer[] {null, new Answer(null, "Mật", List.of(1)),
                    new Answer(Action.ANSWER, " ", List.of(1)), new Answer(Action.ASK, null, List.of()),
                    new Answer(Action.ANSWER, "Mật".repeat(2000), List.of(1))}) {
                llmSays(broken);
                customerAsks("Đơn của mình, sđt 0901234567");
            }
            when(writer.write(anyLong(), anyLong(), any(), any())).thenThrow(new IllegalStateException("Mật 0901234567"));
            customerAsks("Đơn của mình, sđt 0901234567");
        });
        assertThat(warnings).hasSize(6).noneMatch(line -> line.contains("Mật") || line.contains("0901234567"));
    }

    @Test
    void deliberateHandOffsAreNotLoggedAsFailures() {
        List<String> warnings = warningsWhile(() -> {
            for (Answer handOff : new Answer[] {new Answer(Action.HANDOFF, null, null),
                    new Answer(Action.HANDOFF, "Mình chuyển nhân viên nhé", List.of()),
                    new Answer(Action.ANSWER, "Tôi đoán là được", List.of())}) {
                llmSays(handOff);
                customerAsks("Đổi hàng được không?");
            }
            customerAsks("Tôi muốn hoàn tiền");
        });

        verifyHandedOff(4);
        assertThat(warnings).isEmpty();
    }

    private static List<String> warningsWhile(Runnable action) {
        Logger logger = (Logger) LoggerFactory.getLogger(Assistant.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
        } finally {
            logger.detachAppender(appender);
        }
        return appender.list.stream().filter(event -> event.getLevel().isGreaterOrEqual(Level.WARN))
                .map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    void severalMessagesGetOneAnswer() {
        llmSays(new Answer(Action.ANSWER, "Đổi trong 7 ngày", List.of(1)));
        assistantSees(customer(1, "Shop ơi"), customer(2, "Đổi hàng được không?"));

        assistant.respond(SHOP, CONVERSATION);

        verify(conversations).reply(SHOP, CONVERSATION, 2, "Đổi trong 7 ngày", List.of("Đổi trả"));
    }

    @Test
    void staysSilentWhenEveryMessageHasBeenAnswered() {
        assistantSees(customer(1, "Tôi muốn hoàn tiền"), bot(2));

        assistant.respond(SHOP, CONVERSATION);

        verifyNoInteractions(search, writer);
        verify(conversations, never()).handOff(anyLong(), anyLong());
    }

    @Test
    void staysSilentWhenTheConversationIsNoLongerWithTheBot() {
        assistantSees();

        assistant.respond(SHOP, CONVERSATION);

        verifyNoInteractions(search, writer);
        verify(conversations, never()).handOff(anyLong(), anyLong());
    }

    private void customerAsks(String question) {
        assistantSees(customer(1, question));
        assistant.respond(SHOP, CONVERSATION);
    }

    private void assistantSees(MessageResponse... history) {
        when(conversations.history(SHOP, CONVERSATION)).thenReturn(List.of(history));
        when(conversations.tryUseAiReply(SHOP)).thenReturn(true);
        when(search.search(anyLong(), anyString())).thenReturn(
                List.of(new Passage(9, "Đổi trả", "Đổi trong 7 ngày"), new Passage(9, "Đổi trả", "Còn tem")));
    }

    private void llmSays(Answer answer) {
        when(writer.write(anyLong(), anyLong(), any(), any())).thenReturn(new AnswerWriter.Draft(answer, List.of()));
    }

    private void verifyHandedOff(int times) {
        verify(conversations, times(times)).handOff(SHOP, CONVERSATION);
        verify(conversations, never()).reply(anyLong(), anyLong(), anyLong(), any(), any());
    }

    private static MessageResponse customer(long id, String content) {
        return new MessageResponse(id, SenderType.CUSTOMER, content, List.of(), Instant.now());
    }

    private static MessageResponse bot(long id, String... sources) {
        return new MessageResponse(id, SenderType.BOT, "Trả lời", List.of(sources), Instant.now());
    }
}
