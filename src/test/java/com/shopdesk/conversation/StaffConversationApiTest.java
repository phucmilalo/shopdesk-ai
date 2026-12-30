package com.shopdesk.conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestVisitors;
import com.shopdesk.TestVisitors.Visitor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class StaffConversationApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    TestVisitors visitors;

    @Test
    void agentClaimsRepliesAndCloses() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Account agent = accounts.addAgent(owner);
        Visitor visitor = visitors.start(owner);
        visitors.send(visitor, "Còn hàng không?");

        act(agent, visitor, "claim").andExpect(status().isNoContent());
        reply(agent, visitor, "Còn bạn nhé").andExpect(status().isCreated());

        read(agent, visitor)
                .andExpect(jsonPath("$.assignedToMe").value(true))
                .andExpect(jsonPath("$.messages[*].sender", contains("CUSTOMER", "AGENT")));
        read(owner, visitor).andExpect(jsonPath("$.assignedToMe").value(false));
        visitors.read(visitor)
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.messages[*].content", contains("Còn hàng không?", "Còn bạn nhé")));

        act(agent, visitor, "close").andExpect(status().isNoContent());
        reply(agent, visitor, "Quên mất").andExpect(status().isConflict());
        visitors.read(visitor).andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    void onlyOneOf20SimultaneousClaimsSucceeds() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        List<Account> staff = List.of(owner, accounts.addAgent(owner));
        Visitor visitor = visitors.start(owner);

        List<Callable<Integer>> claims = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Account account = staff.get(i % staff.size());
            claims.add(() -> act(account, visitor, "claim").andReturn().getResponse().getStatus());
        }
        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (Future<Integer> result : pool.invokeAll(claims)) {
                statuses.add(result.get());
            }
        }

        assertThat(statuses).hasSize(20).containsOnly(204, 409).containsOnlyOnce(204);
    }

    @Test
    void onlyTheAssignedPersonCanReply() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Account agent = accounts.addAgent(owner);
        Visitor visitor = visitors.start(owner);

        reply(agent, visitor, "Chưa nhận").andExpect(status().isConflict());
        act(agent, visitor, "claim");
        reply(owner, visitor, "Người khác đã nhận").andExpect(status().isConflict());
    }

    @Test
    void conversationOfAnotherShopIsNotFound() throws Exception {
        Visitor visitor = visitors.start(accounts.registerOwnerWithoutBot());
        Account stranger = accounts.registerOwner();

        read(stranger, visitor).andExpect(status().isNotFound());
        act(stranger, visitor, "claim").andExpect(status().isNotFound());
        reply(stranger, visitor, "Xin chào").andExpect(status().isNotFound());
        act(stranger, visitor, "close").andExpect(status().isNotFound());
        list(stranger, "").andExpect(jsonPath("$.content").isEmpty());
        visitors.read(visitor).andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    void staffSeeAndTakeOverConversationsWithTheBot() throws Exception {
        Account owner = accounts.registerOwner();
        Account agent = accounts.addAgent(owner);
        Visitor visitor = visitors.start(owner);

        list(agent, "?status=WAITING").andExpect(jsonPath("$.content").isEmpty());
        list(agent, "?status=BOT").andExpect(jsonPath("$.content[*].id", contains(visitor.conversationId())));

        act(agent, visitor, "claim").andExpect(status().isNoContent());
        reply(agent, visitor, "Mình hỗ trợ bạn nhé").andExpect(status().isCreated());
        list(agent, "?status=BOT").andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void queueShowsTheLongestWaitingFirst() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor first = visitors.start(owner);
        Visitor second = visitors.start(owner);
        Visitor claimed = visitors.start(owner);
        act(owner, claimed, "claim");
        visitors.send(first, "Còn ai không?");

        list(owner, "?status=WAITING")
                .andExpect(jsonPath("$.content[*].id", contains(first.conversationId(), second.conversationId())));
        list(owner, "?status=ASSIGNED")
                .andExpect(jsonPath("$.content[*].id", contains(claimed.conversationId())))
                .andExpect(jsonPath("$.content[0].assignedTo").isNumber());
    }

    private ResultActions list(Account account, String query) throws Exception {
        return mvc.perform(get("/api/conversations" + query).header("Authorization", account.bearer()));
    }

    private ResultActions read(Account account, Visitor visitor) throws Exception {
        return mvc.perform(get("/api/conversations/{id}/messages", visitor.conversationId())
                .header("Authorization", account.bearer()));
    }

    private ResultActions act(Account account, Visitor visitor, String action) throws Exception {
        return mvc.perform(post("/api/conversations/{id}/" + action, visitor.conversationId())
                .header("Authorization", account.bearer()));
    }

    private ResultActions reply(Account account, Visitor visitor, String content) throws Exception {
        return mvc.perform(post("/api/conversations/{id}/messages", visitor.conversationId())
                .header("Authorization", account.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"content": "%s"}
                        """.formatted(content)));
    }
}
