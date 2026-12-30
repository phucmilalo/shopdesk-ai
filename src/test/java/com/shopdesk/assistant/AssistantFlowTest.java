package com.shopdesk.assistant;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestChatModel;
import com.shopdesk.TestDocuments;
import com.shopdesk.TestEmbeddings;
import com.shopdesk.TestVisitors;
import com.shopdesk.TestVisitors.Visitor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Từ lúc khách gửi tin tới lúc thấy câu trả lời, chỉ thay Gemini bằng bản giả. */
@IntegrationTest
class AssistantFlowTest {

    @Autowired
    TestAccounts accounts;
    @Autowired
    TestVisitors visitors;
    @Autowired
    Assistant assistant;
    @Autowired
    TestDocuments documents;
    @Autowired
    TestChatModel gemini;
    @Autowired
    TestEmbeddings embeddings;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    MockMvc mvc;

    Account owner;
    Visitor visitor;

    @BeforeEach
    void conversationWithTheBot() throws Exception {
        gemini.sent.clear();
        embeddings.sent.clear();
        owner = accounts.registerOwner();
        documents.createReady(owner, "Đổi trả", "Đổi trong bảy ngày {còn tem}");
        visitor = visitors.start(owner);
    }

    @Test
    void visitorSeesTheAnswerWithItsSource() throws Exception {
        gemini.script = prompt -> json("ANSWER", "Bạn được đổi trong bảy ngày", "[1]");

        visitors.send(visitor, "Đổi hàng được không?");

        awaitHistory("$.messages[1].content", "Bạn được đổi trong bảy ngày");
        assertThat(JsonPath.<List<String>>read(history(), "$.messages[1].sources")).containsExactly("Đổi trả");
        assertThat(JsonPath.<String>read(history(), "$.messages[1].sender")).isEqualTo("BOT");
        assertThat(JsonPath.<String>read(history(), "$.status")).isEqualTo("BOT");
    }

    @Test
    void orderIsFoundWithoutThePhoneNumberEverReachingGemini() throws Exception {
        jdbc.update("""
                INSERT INTO orders (shop_id, code, customer_phone, status)
                SELECT shop_id, 'DH001', '0912345678', 'SHIPPING' FROM users WHERE email = ?
                """, owner.email());
        gemini.script = prompt -> prompt.getInstructions().getLast() instanceof ToolResponseMessage
                ? json("ANSWER", "Đơn đang giao", "[]")
                : AssistantMessage.builder().content("").toolCalls(List.of(
                        new AssistantMessage.ToolCall("1", "function", "findOrder", "{\"code\": \"DH001\"}"))).build();

        visitors.send(visitor, "Đơn DH001, sđt 0912 345 678 tới đâu rồi?");

        awaitHistory("$.messages[1].content", "Đơn đang giao");
        assertThat(JsonPath.<List<String>>read(history(), "$.messages[1].sources")).containsExactly("Đơn hàng DH001");
        String everythingSent = gemini.sent.stream().flatMap(prompt -> prompt.getInstructions().stream())
                .map(Object::toString).collect(Collectors.joining("\n")) + embeddings.sent;
        assertThat(everythingSent).contains("Đơn DH001", "SHIPPING", "[số điện thoại]");
        assertThat(everythingSent.replaceAll("[\\s.-]", "")).doesNotContain("912345678");
    }

    @Test
    void answerIsDroppedWhenAnAgentTookOverMeanwhile() throws Exception {
        gemini.script = prompt -> {
            claim();
            return json("ANSWER", "Trả lời muộn", "[1]");
        };

        visitors.send(visitor, "Đổi hàng được không?");

        awaitHistory("$.status", "ASSIGNED");
        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(2))
                .until(() -> !history().contains("Trả lời muộn"));
    }

    @Test
    void brokenGeminiMovesTheConversationToTheQueue() throws Exception {
        gemini.script = prompt -> {
            throw new IllegalStateException("Gemini lỗi (giả lập)");
        };

        visitors.send(visitor, "Đổi hàng được không?");

        awaitHistory("$.status", "WAITING");
        staffServeTheCustomer();
    }

    @Test
    void switchingTheBotOffLeavesEveryCustomerToTheStaff() throws Exception {
        gemini.script = prompt -> json("ANSWER", "Bot vẫn trả lời", "[1]");
        accounts.switchBot(owner, false).andExpect(status().isNoContent());

        visitors.send(visitor, "Đổi hàng được không?"); // hội thoại mở từ lúc bot còn bật

        awaitHistory("$.status", "WAITING");
        staffServeTheCustomer();

        visitor = visitors.start(owner);
        awaitHistory("$.status", "WAITING");
        visitors.send(visitor, "Còn size L không?");
        staffServeTheCustomer();
        assertThat(gemini.sent).isEmpty();
        assertThat(embeddings.sent).noneMatch(text -> text.contains("Đổi hàng") || text.contains("size L"));
    }

    @Test
    void customerGoesToTheStaffWhenTheShopHasNoAiReplyLeftToday() throws Exception {
        gemini.script = prompt -> json("ANSWER", "Bạn được đổi trong bảy ngày", "[1]");
        visitors.send(visitor, "Đổi hàng được không?");
        awaitHistory("$.messages[1].sender", "BOT");
        assertThat(jdbc.update("""
                UPDATE ai_replies SET used = 200
                WHERE used = 1 AND shop_id = (SELECT shop_id FROM users WHERE email = ?)
                """, owner.email())).as("câu trả lời trên tính đúng một lượt").isEqualTo(1);
        gemini.sent.clear();

        visitors.send(visitor, "Còn trả hàng thì sao?");

        awaitHistory("$.status", "WAITING");
        assertThat(gemini.sent).isEmpty();
        staffServeTheCustomer();
    }

    private void staffServeTheCustomer() throws Exception {
        claim();
        mvc.perform(post("/api/conversations/{id}/messages", visitor.conversationId())
                .header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\": \"Nhân viên đây ạ\"}")).andExpect(status().isCreated());
        assertThat(history()).contains("Nhân viên đây ạ").doesNotContain("Bot vẫn trả lời");
    }

    @Test
    void messageSentWhileTheBotIsWritingGetsOneAnswerForEverything() throws Exception {
        gemini.script = prompt -> {
            if (lastQuestion(prompt).equals("Đổi hàng được không?")) {
                sendQuietly(visitor, "Đổi trong mấy ngày?");
            }
            return json("ANSWER", "Trả lời: " + lastQuestion(prompt), "[1]");
        };

        visitors.send(visitor, "Đổi hàng được không?");

        awaitHistory("$.messages[2].content", "Trả lời: Đổi trong mấy ngày?");
        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(2))
                .until(() -> JsonPath.<List<?>>read(history(), "$.messages").size() == 3);
    }

    @Test
    void messageThatWaitedForABusyBotIsStillAnswered() throws Exception {
        CountDownLatch othersMayFinish = new CountDownLatch(1);
        CountDownLatch firstMayFinish = new CountDownLatch(1);
        AtomicInteger writing = new AtomicInteger();
        gemini.script = prompt -> {
            writing.incrementAndGet();
            String question = lastQuestion(prompt);
            if (question.startsWith("Đổi hộ")) {
                waitFor(othersMayFinish);
            } else if (question.equals("Đổi hàng được không?")) {
                waitFor(firstMayFinish);
            }
            return json("ANSWER", "Trả lời: " + question, "[1]");
        };
        try {
            visitors.send(visitor, "Đổi hàng được không?");
            for (int i = 0; i < 3; i++) {
                visitors.send(visitors.start(owner), "Đổi hộ người khác");
            }
            await().until(() -> writing.get() == 4);
            visitors.send(visitor, "Đổi trong mấy ngày?");
            firstMayFinish.countDown();

            awaitHistory("$.messages[-1:].content", "Trả lời: Đổi trong mấy ngày?");
        } finally {
            firstMayFinish.countDown();
            othersMayFinish.countDown();
        }
    }

    @Test
    void oneCustomerCannotKeepOtherShopsWaiting() throws Exception {
        CountDownLatch mayFinish = new CountDownLatch(1);
        gemini.script = prompt -> {
            if (lastQuestion(prompt).startsWith("Đổi dồn")) {
                waitFor(mayFinish);
            }
            return json("ANSWER", "Trả lời: " + lastQuestion(prompt), "[1]");
        };
        Visitor flooding = visitor;
        Account otherOwner = accounts.registerOwner();
        documents.createReady(otherOwner, "Đổi trả", "Đổi trong ba ngày");
        try {
            for (int i = 1; i <= 4; i++) {
                visitors.send(flooding, "Đổi dồn " + i);
                Thread.sleep(200); // đủ để lượt trước bắt đầu gọi AI
            }
            visitor = visitors.start(otherOwner);
            visitors.send(visitor, "Đổi hàng được không?");

            awaitHistory("$.messages[1].content", "Trả lời: Đổi hàng được không?");
        } finally {
            mayFinish.countDown();
        }
        visitor = flooding;
        awaitHistory("$.messages[4].content", "Trả lời: Đổi dồn 4");
        assertThat(JsonPath.<List<?>>read(history(), "$.messages")).hasSize(5);
    }

    @Test
    void messagesLeftUnansweredByARestartAreAnswered() {
        gemini.script = prompt -> json("ANSWER", "Trả lời: " + lastQuestion(prompt), "[1]");
        jdbc.update("INSERT INTO messages (conversation_id, sender_type, content) VALUES (?, 'CUSTOMER', ?)",
                visitor.conversationId(), "Đổi hàng được không?");

        assistant.resumeUnanswered();

        awaitHistory("$.messages[1].content", "Trả lời: Đổi hàng được không?");
    }

    @Test
    void thirdQuestionInARowIsNotSentEvenAfterManyShortMessages() throws Exception {
        gemini.script = prompt -> json("ASK", "Bạn cho mình mã đơn nhé?", "[]");
        jdbc.update("""
                INSERT INTO messages (conversation_id, sender_type, content)
                SELECT ?, CASE WHEN i IN (2, 3) THEN 'BOT' ELSE 'CUSTOMER' END, 'Đơn' FROM generate_series(1, 14) i
                """, visitor.conversationId());

        visitors.send(visitor, "Áo màu đen");

        awaitHistory("$.status", "WAITING");
    }

    @Test
    void endlessOrderLookupsStopEarly() throws Exception {
        gemini.script = prompt -> AssistantMessage.builder().content("").toolCalls(List.of(
                new AssistantMessage.ToolCall("1", "function", "findOrder", "{\"code\": \"DH001\"}"))).build();

        visitors.send(visitor, "Đơn DH001, sđt 0912345678 tới đâu rồi?");

        awaitHistory("$.status", "WAITING");
        assertThat(gemini.sent).hasSizeLessThanOrEqualTo(6);
    }

    @Test
    void onlyTheTenLatestMessagesAreSent() throws Exception {
        gemini.script = prompt -> json("ANSWER", "Trả lời: " + lastQuestion(prompt), "[1]");
        for (int i = 1; i <= 7; i++) {
            visitors.send(visitor, "Đổi lần " + i);
            awaitHistory("$.messages[-1:].content", "Trả lời: Đổi lần " + i);
        }

        assertThat(gemini.sent.getLast().getInstructions()).hasSizeLessThanOrEqualTo(11); // 1 tin hệ thống
    }

    private void sendQuietly(Visitor from, String content) {
        try {
            visitors.send(from, content);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void waitFor(CountDownLatch latch) {
        try {
            latch.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String lastQuestion(Prompt prompt) {
        return prompt.getInstructions().getLast().getText();
    }

    private void claim() {
        try {
            mvc.perform(post("/api/conversations/{id}/claim", visitor.conversationId())
                    .header("Authorization", owner.bearer())).andExpect(status().is2xxSuccessful());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void awaitHistory(String path, String expected) {
        await().atMost(Duration.ofSeconds(10)).ignoreExceptions()
                .until(() -> {
                    Object found = JsonPath.read(history(), path);
                    // Đường dẫn [-1:] trả về danh sách một phần tử
                    return expected.equals(found instanceof List<?> list ? list.getFirst() : found);
                });
    }

    private String history() throws Exception {
        return visitors.read(visitor).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private static AssistantMessage json(String action, String content, String sources) {
        return new AssistantMessage("""
                {"action": "%s", "content": "%s", "sources": %s}
                """.formatted(action, content, sources));
    }
}
