package com.shopdesk.assistant;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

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

        verify(conversations).reply(SHOP, CONVERSATION, "Đổi trong 7 ngày", List.of("Đổi trả"));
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
        assistant.respond(SHOP, CONVERSATION, 3);
        verify(conversations).reply(SHOP, CONVERSATION, "Bạn cho mình mã đơn nhé?", List.of());

        assistantSees(customer(1, "Đơn của mình đâu"), bot(2), customer(3, "Đơn hôm qua"), bot(4), customer(5, "Áo"));
        assistant.respond(SHOP, CONVERSATION, 5);
        verify(conversations).handOff(SHOP, CONVERSATION);
    }

    @Test
    void anAnswerInBetweenResetsTheAskCount() {
        llmSays(new Answer(Action.ASK, "Mã đơn nào ạ?", List.of()));
        assistantSees(customer(1, "A"), bot(2), customer(3, "B"), bot(4, "Đổi trả"), customer(5, "C"), bot(6),
                customer(7, "D"));

        assistant.respond(SHOP, CONVERSATION, 7);

        verify(conversations).reply(SHOP, CONVERSATION, "Mã đơn nào ạ?", List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Tôi muốn HOÀN TIỀN", "cho minh hoan tien", "trả lại tiền cho tôi", "Tôi sẽ khiếu nại",
            "cho mình gặp nhân viên", "nói chuyện với người thật đi", "gap chu shop"})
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

        assistant.respond(SHOP, CONVERSATION, 1);

        verifyHandedOff(1);
        verifyNoInteractions(search, writer);
    }

    @Test
    void failingLlmGoesToAnAgent() {
        when(writer.write(anyLong(), anyLong(), any(), any())).thenThrow(new IllegalStateException("Gemini lỗi"));

        customerAsks("Đổi hàng được không?");

        verifyHandedOff(1);
    }

    @Test
    void onlyTheLatestMessageIsAnsweredWhenTheCustomerSendsSeveral() {
        assistantSees(customer(1, "Shop ơi"), customer(2, "Đổi hàng được không?"));

        assistant.respond(SHOP, CONVERSATION, 1);

        verifyNoInteractions(writer);
        verify(conversations, never()).handOff(anyLong(), anyLong());
    }

    @Test
    void staysSilentWhenTheConversationIsNoLongerWithTheBot() {
        assistantSees();

        assistant.respond(SHOP, CONVERSATION, 1);

        verifyNoInteractions(search, writer);
        verify(conversations, never()).handOff(anyLong(), anyLong());
    }

    private void customerAsks(String question) {
        assistantSees(customer(1, question));
        assistant.respond(SHOP, CONVERSATION, 1);
    }

    private void assistantSees(MessageResponse... history) {
        when(conversations.recentMessages(SHOP, CONVERSATION)).thenReturn(List.of(history));
        when(conversations.tryUseAiReply(SHOP)).thenReturn(true);
        when(search.search(anyLong(), anyString())).thenReturn(
                List.of(new Passage(9, "Đổi trả", "Đổi trong 7 ngày"), new Passage(9, "Đổi trả", "Còn tem")));
    }

    private void llmSays(Answer answer) {
        when(writer.write(anyLong(), anyLong(), any(), any())).thenReturn(new AnswerWriter.Draft(answer, List.of()));
    }

    private void verifyHandedOff(int times) {
        verify(conversations, times(times)).handOff(SHOP, CONVERSATION);
        verify(conversations, never()).reply(anyLong(), anyLong(), any(), any());
    }

    private static MessageResponse customer(long id, String content) {
        return new MessageResponse(id, SenderType.CUSTOMER, content, List.of(), Instant.now());
    }

    private static MessageResponse bot(long id, String... sources) {
        return new MessageResponse(id, SenderType.BOT, "Trả lời", List.of(sources), Instant.now());
    }
}
