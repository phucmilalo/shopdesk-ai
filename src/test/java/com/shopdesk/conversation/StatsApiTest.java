package com.shopdesk.conversation;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestVisitors;
import com.shopdesk.TestVisitors.Visitor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class StatsApiTest {

    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    TestVisitors visitors;
    @Autowired
    JdbcTemplate jdbc;

    Account owner;

    @BeforeEach
    void newShop() throws Exception {
        owner = accounts.registerOwner();
    }

    @Test
    void countsSevenVietnameseDaysOfThisShopOnly() throws Exception {
        LocalDate today = LocalDate.now(VIETNAM);
        Instant firstMidnight = today.minusDays(6).atStartOfDay(VIETNAM).toInstant();
        Instant now = Instant.now();
        Instant quiet = now.minus(Duration.ofMinutes(61));
        Instant recent = now.minus(Duration.ofMinutes(55));

        // Bot tự xử lý xong
        insert(owner, "BOT", false, firstMidnight, quiet, "CUSTOMER", "BOT");
        insert(owner, "CLOSED", false, recent, now, "CUSTOMER", "BOT", "CUSTOMER", "BOT");
        // Đang diễn ra, hoặc bot chưa trả lời được câu nào
        insert(owner, "BOT", false, recent, recent, "CUSTOMER", "BOT");
        insert(owner, "BOT", false, quiet, quiet, "CUSTOMER");
        insert(owner, "CLOSED", false, quiet, quiet, "CUSTOMER");
        // Đã chuyển nhân viên
        insert(owner, "WAITING", true, quiet, quiet, "CUSTOMER");
        insert(owner, "ASSIGNED", true, quiet, quiet, "CUSTOMER", "AGENT");
        insert(owner, "CLOSED", true, quiet, quiet, "CUSTOMER", "BOT", "AGENT");
        // Không tính: khách không nhắn gì, mở trước khoảng 7 ngày, của shop khác
        insert(owner, "WAITING", true, quiet, quiet);
        long older = insert(owner, "CLOSED", false, firstMidnight.minusSeconds(1), quiet, "CUSTOMER", "BOT");
        insert(accounts.registerOwner(), "CLOSED", true, quiet, quiet, "CUSTOMER", "BOT");
        // Tin mới trong hội thoại cũ vẫn là tin của 7 ngày này
        insertMessage(older, "CUSTOMER", firstMidnight);

        insertAiReplies(today.minusDays(1), 99);
        insertAiReplies(today, 37);

        stats(owner).andExpect(status().isOk()).andExpect(content().json("""
                {"conversations": 8, "resolvedByBot": 2, "handedOff": 3, "customerMessages": 10,
                 "aiRepliesToday": 37, "aiRepliesPerDay": 200}
                """));
    }

    @Test
    void everyWayToTheStaffIsRememberedAfterTheConversationIsClosed() throws Exception {
        Visitor asked = visitors.start(owner);
        visitors.act(asked, "handoff");
        visitors.send(asked, "Alo");

        Visitor claimed = visitors.start(owner);
        mvc.perform(post("/api/conversations/{id}/claim", claimed.conversationId())
                .header("Authorization", owner.bearer())).andExpect(status().isNoContent());
        visitors.send(claimed, "Alo");

        Visitor handedOffByBot = visitors.start(owner);
        visitors.send(handedOffByBot, "Tôi muốn hoàn tiền");
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                visitors.read(handedOffByBot).andExpect(jsonPath("$.status").value("WAITING")));

        Visitor onlyWithBot = visitors.start(owner);
        insertMessage(onlyWithBot.conversationId(), "CUSTOMER", Instant.now());

        accounts.switchBot(owner, false);
        Visitor startedInTheQueue = visitors.start(owner);
        visitors.send(startedInTheQueue, "Alo");

        for (Visitor visitor : new Visitor[] {asked, claimed, handedOffByBot, onlyWithBot, startedInTheQueue}) {
            visitors.act(visitor, "close").andExpect(status().isNoContent());
        }

        stats(owner)
                .andExpect(jsonPath("$.conversations").value(5))
                .andExpect(jsonPath("$.handedOff").value(4))
                .andExpect(jsonPath("$.resolvedByBot").value(0));
    }

    @Test
    void newShopHasOnlyZeros() throws Exception {
        stats(owner).andExpect(status().isOk()).andExpect(content().json("""
                {"conversations": 0, "resolvedByBot": 0, "handedOff": 0, "customerMessages": 0,
                 "aiRepliesToday": 0, "aiRepliesPerDay": 200}
                """));
    }

    @Test
    void agentCannotSeeStats() throws Exception {
        stats(accounts.addAgent(owner)).andExpect(status().isForbidden());
    }

    private ResultActions stats(Account account) throws Exception {
        return mvc.perform(get("/api/stats").header("Authorization", account.bearer()));
    }

    /** Các tin đều được gửi lúc mở hội thoại. */
    private long insert(Account shopOwner, String status, boolean handedOff, Instant createdAt, Instant updatedAt,
            String... senders) {
        long id = jdbc.queryForObject("""
                INSERT INTO conversations (shop_id, visitor_token_hash, status, assigned_to, handed_off,
                        created_at, updated_at)
                SELECT shop_id, repeat('0', 64), ?, CASE WHEN ? = 'ASSIGNED' THEN id END, ?, ?, ?
                FROM users WHERE email = ? RETURNING id
                """, Long.class, status, status, handedOff, Timestamp.from(createdAt), Timestamp.from(updatedAt),
                shopOwner.email());
        for (String sender : senders) {
            insertMessage(id, sender, createdAt);
        }
        return id;
    }

    private void insertMessage(long conversationId, String sender, Instant createdAt) {
        jdbc.update("INSERT INTO messages (conversation_id, sender_type, content, created_at) VALUES (?, ?, 'Tin', ?)",
                conversationId, sender, Timestamp.from(createdAt));
    }

    private void insertAiReplies(LocalDate day, int used) {
        jdbc.update("INSERT INTO ai_replies (shop_id, day, used) SELECT shop_id, ?, ? FROM users WHERE email = ?",
                day, used, owner.email());
    }
}
