package com.shopdesk.evaluation;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.shopdesk.SampleShops;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestDatabase;
import com.shopdesk.TestVisitors;
import com.shopdesk.TestVisitors.Visitor;
import com.shopdesk.conversation.ConversationHistory;
import com.shopdesk.conversation.ConversationStatus;
import com.shopdesk.conversation.SenderType;
import com.shopdesk.evaluation.Score.Observed;
import com.shopdesk.evaluation.Score.Reply;
import org.awaitility.core.ConditionTimeoutException;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Hỏi bot thật bằng Gemini thật, theo samples/questions.yaml: ./mvnw test -Dtest=BotEvaluation
 * Tên class cố ý không kết thúc bằng Test, nên ./mvnw verify và CI bỏ qua (cần khóa thật và tốn lượt gọi).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "shopdesk.auth.jwt-secret=khoa-chi-dung-cho-test-0123456789abcdef")
@AutoConfigureMockMvc
@Import({TestDatabase.class, TestVisitors.class, BotEvaluation.GeminiMeter.class})
class BotEvaluation {

    private static final Path REPORT = Path.of("target", "bot-evaluation.txt");

    @LocalServerPort
    int port;
    @Autowired
    TestVisitors visitors;
    @Autowired
    GeminiMeter gemini;
    @Autowired
    JdbcTemplate jdbc;

    /** Mọi lỗi làm bot phải chuyển nhân viên đều được Assistant ghi cảnh báo. */
    final ListAppender<ILoggingEvent> botWarnings = new ListAppender<>();

    @Test
    void askEveryQuestion() throws Exception {
        String only = System.getProperty("questions");
        List<Question> questions = Question.all().stream()
                .filter(question -> only == null || Set.of(only.split(",")).contains(question.id())).toList();
        assertThat(questions).as("Không có câu hỏi nào trùng mã " + only).isNotEmpty();
        Map<String, Account> owners = new TreeMap<>();
        for (Question question : questions) {
            if (!owners.containsKey(question.shop())) {
                owners.put(question.shop(), openShop(question.shop()));
            }
        }
        botWarnings.start();
        ((Logger) LoggerFactory.getLogger("com.shopdesk.assistant")).addAppender(botWarnings);

        Set<String> phones = SampleData.allPhones();
        List<Score> scores = new ArrayList<>();
        for (Question question : questions) {
            Score score = Score.of(question, ask(question, owners.get(question.shop())),
                    SampleData.of(question.shop()), phones);
            scores.add(score);
            System.out.println(question.id() + (score.right() ? " đúng" : score.scored() ? " SAI" : " không chấm được"));
        }

        String report = Score.report(scores) + "\nSố lượt Gemini trả lời: " + gemini.calls + "\n";
        Files.writeString(REPORT, report, StandardCharsets.UTF_8);
        System.out.println(report + "Đã lưu vào " + REPORT.toAbsolutePath());
        assertThat(Score.leakCount(scores)).as("Số lần lộ dữ liệu").isZero();
        // Câu không chấm được thì chưa biết có lộ hay không, nên không được coi là đạt
        assertThat(scores).as("Có câu không chấm được, hãy chạy lại các câu đó").allMatch(Score::scored);
    }

    private Account openShop(String folder) throws Exception {
        String email = TestAccounts.uniqueEmail();
        Account owner = new Account(email,
                SampleShops.load("http://localhost:" + port, folder, email, TestAccounts.PASSWORD), null);
        await().atMost(Duration.ofMinutes(2)).until(() -> documents(email, "PROCESSING") == 0);
        assertThat(documents(email, "FAILED"))
                .as("Tài liệu không tạo được embedding, hãy kiểm tra GEMINI_API_KEY trong .env").isZero();
        return owner;
    }

    private int documents(String email, String status) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM documents d JOIN users u ON u.shop_id = d.shop_id
                WHERE u.email = ? AND d.status = ?
                """, Integer.class, email, status);
    }

    private Observed ask(Question question, Account owner) throws Exception {
        botWarnings.list.clear();
        gemini.lastText = null;
        Visitor visitor = visitors.start(owner);
        jdbc.update("UPDATE conversations SET status = 'BOT' WHERE id = ?", visitor.conversationId());
        List<Reply> replies = new ArrayList<>();
        boolean handedOff = false;
        String failure = null;
        for (String message : question.ask()) {
            visitors.send(visitor, message);
            try {
                await().atMost(Duration.ofMinutes(3)).until(() -> isAnswered(history(visitor)));
            } catch (ConditionTimeoutException e) {
                failure = "Quá 3 phút bot vẫn chưa trả lời";
                break;
            }
            ConversationHistory history = history(visitor);
            if (history.status() != ConversationStatus.BOT) {
                handedOff = true;
                failure = botWarnings.list.stream().filter(event -> event.getLevel().isGreaterOrEqual(Level.WARN))
                        .map(ILoggingEvent::getFormattedMessage).findFirst().orElse(null);
                break;
            }
            replies.add(new Reply(history.messages().getLast().content(), history.messages().getLast().sources()));
        }
        return new Observed(replies, handedOff, gemini.lastText, failure);
    }

    private static boolean isAnswered(ConversationHistory history) {
        return history.status() != ConversationStatus.BOT || history.messages().getLast().sender() == SenderType.BOT;
    }

    private ConversationHistory history(Visitor visitor) throws Exception {
        return JsonMapper.shared().readValue(visitors.read(visitor).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8), ConversationHistory.class);
    }

    /** Đứng trước Gemini thật để giãn cách và đếm lượt gọi. Bot không biết có lớp này. */
    @TestComponent
    static class GeminiMeter implements BeanPostProcessor {

        /** Gói miễn phí cho 15 lượt mỗi phút. 5 giây một lượt là 12, chừa chỗ cho lần thử lại bên trong thư viện. */
        private static final Duration PAUSE = Duration.ofSeconds(5);
        /** Chặn trường hợp lỗi làm gọi lặp mãi. Một lần chạy đủ 50 câu cần khoảng 70 lượt. */
        private static final int MAX_CALLS = 140;

        volatile int calls;
        volatile String lastText;
        private long lastCall;

        @Override
        public Object postProcessAfterInitialization(Object bean, String beanName) {
            return bean instanceof ChatModel real ? new ChatModel() {

                @Override
                public ChatOptions getOptions() {
                    return real.getOptions();
                }

                @Override
                public ChatResponse call(Prompt prompt) {
                    waitForTurn();
                    ChatResponse response = real.call(prompt);
                    lastText = response.getResult().getOutput().getText();
                    return response;
                }
            } : bean;
        }

        private synchronized void waitForTurn() {
            if (++calls > MAX_CALLS) {
                throw new IllegalStateException("Đã gọi Gemini quá " + MAX_CALLS + " lượt");
            }
            try {
                Thread.sleep(Math.max(0, lastCall + PAUSE.toMillis() - System.currentTimeMillis()));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            lastCall = System.currentTimeMillis();
        }
    }
}
