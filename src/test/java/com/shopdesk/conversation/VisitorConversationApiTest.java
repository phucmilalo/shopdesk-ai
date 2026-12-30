package com.shopdesk.conversation;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestVisitors;
import com.shopdesk.TestVisitors.Visitor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class VisitorConversationApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    TestVisitors visitors;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void visitorSendsAndReadsMessagesWithoutAnAccount() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwnerWithoutBot());

        visitors.send(visitor, "Còn hàng không?")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sender").value("CUSTOMER"));
        visitors.send(visitor, "Size M");

        visitors.read(visitor)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.messages[*].content", contains("Còn hàng không?", "Size M")));
    }

    @Test
    void wrongTokenGivesNoAccess() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwnerWithoutBot());
        Visitor other = visitors.start(accounts.registerOwnerWithoutBot());
        Visitor intruder = new Visitor(visitor.conversationId(), other.token());

        visitors.read(intruder).andExpect(status().isNotFound());
        visitors.send(intruder, "Xin chào").andExpect(status().isNotFound());
        visitors.act(intruder, "handoff").andExpect(status().isNotFound());
        visitors.act(intruder, "close").andExpect(status().isNotFound());

        visitors.read(visitor)
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.messages").isEmpty());
    }

    @Test
    void unknownShopIsNotFound() throws Exception {
        mvc.perform(post("/api/public/shops/khong-co/conversations")).andExpect(status().isNotFound());
    }

    @Test
    void messageOver1000CharactersIsRejected() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwnerWithoutBot());

        visitors.send(visitor, "a".repeat(1000)).andExpect(status().isCreated());
        visitors.send(visitor, "a".repeat(1001)).andExpect(status().isBadRequest());
    }

    @Test
    void visitorCannotSendMoreThan20MessagesPerMinute() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwnerWithoutBot());
        for (int i = 0; i < 20; i++) {
            visitors.send(visitor, "Tin " + i).andExpect(status().isCreated());
        }

        visitors.send(visitor, "Tin thừa").andExpect(status().isTooManyRequests());

        jdbc.update("UPDATE messages SET created_at = created_at - interval '1 minute' WHERE conversation_id = ?",
                visitor.conversationId());
        visitors.send(visitor, "Một phút sau").andExpect(status().isCreated());
    }

    @Test
    void oneAddressCannotOpenMoreThan20ConversationsPerHour() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor first = visitors.start(owner, "10.0.1.1");
        for (int i = 1; i < 20; i++) {
            visitors.start(owner, "10.0.1.1");
        }

        visitors.open(owner, "10.0.1.1").andExpect(status().isTooManyRequests());

        visitors.open(owner, "10.0.1.2").andExpect(status().isCreated());
        visitors.send(first, "Vẫn nhắn tiếp được").andExpect(status().isCreated());
    }

    @Test
    void closedConversationAcceptsNoMoreMessages() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwnerWithoutBot());

        visitors.act(visitor, "close").andExpect(status().isNoContent());

        visitors.send(visitor, "Còn ai không?").andExpect(status().isConflict());
        visitors.act(visitor, "handoff").andExpect(status().isConflict());
        visitors.read(visitor).andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    void askingForAnAgentMovesTheConversationFromBotToTheQueue() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwner());
        visitors.read(visitor).andExpect(jsonPath("$.status").value("BOT"));

        visitors.act(visitor, "handoff").andExpect(status().isNoContent());

        visitors.read(visitor).andExpect(jsonPath("$.status").value("WAITING"));
    }
}
