package com.shopdesk.conversation;

import com.jayway.jsonpath.JsonPath;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ReceiptApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    TestVisitors visitors;

    @Test
    void customerSeesWhenStaffReceiveAndReadTheMessage() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor visitor = visitors.start(owner);
        int message = send(visitor, "Còn hàng không?");
        expectForCustomer(visitor, 0, 0);

        staffReceive(owner).andExpect(status().isNoContent());
        expectForCustomer(visitor, message, 0);

        staffSee(owner, visitor, message).andExpect(status().isNoContent());
        expectForCustomer(visitor, message, message);
    }

    @Test
    void staffSeeWhenTheCustomerReceivesAndReadsTheReply() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor visitor = visitors.start(owner);
        int reply = claimAndReply(owner, visitor);
        expectForStaff(owner, visitor, 0, 0);

        customerGets(visitor, reply, false).andExpect(status().isNoContent());
        expectForStaff(owner, visitor, reply, 0);

        customerGets(visitor, reply, true).andExpect(status().isNoContent());
        expectForStaff(owner, visitor, reply, reply);
    }

    @Test
    void lateReceiptForAnOlderMessageChangesNothing() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor visitor = visitors.start(owner);
        int first = send(visitor, "Tin một");
        int second = send(visitor, "Tin hai");

        staffSee(owner, visitor, second);
        staffSee(owner, visitor, first).andExpect(status().isNoContent());

        expectForCustomer(visitor, 0, second);
    }

    /** Nếu tin vào số do trình duyệt gửi, một số thật lớn sẽ làm mọi tin sau này bị coi là đã xem. */
    @Test
    void messageOutsideTheConversationIsIgnored() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Visitor visitor = visitors.start(owner);
        send(visitor, "Xin chào");
        int elsewhere = send(visitors.start(owner), "Hội thoại khác");

        staffSee(owner, visitor, elsewhere);
        customerGets(visitor, Integer.MAX_VALUE, true);

        expectForCustomer(visitor, 0, 0);
        expectForStaff(owner, visitor, 0, 0);
    }

    @Test
    void othersCannotMarkMessages() throws Exception {
        Account owner = accounts.registerOwnerWithoutBot();
        Account stranger = accounts.registerOwnerWithoutBot();
        Visitor visitor = visitors.start(owner);
        int message = send(visitor, "Xin chào");
        Visitor intruder = new Visitor(visitor.conversationId(), visitors.start(owner).token());

        staffReceive(stranger).andExpect(status().isNoContent());
        staffSee(stranger, visitor, message).andExpect(status().isNotFound());
        customerGets(intruder, message, true).andExpect(status().isNotFound());

        expectForCustomer(visitor, 0, 0);
        expectForStaff(owner, visitor, 0, 0);
    }

    private int send(Visitor visitor, String content) throws Exception {
        return idOf(visitors.send(visitor, content));
    }

    private int claimAndReply(Account account, Visitor visitor) throws Exception {
        mvc.perform(post("/api/conversations/{id}/claim", visitor.conversationId())
                .header("Authorization", account.bearer()));
        return idOf(mvc.perform(post("/api/conversations/{id}/messages", visitor.conversationId())
                .header("Authorization", account.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\": \"Còn bạn nhé\"}")));
    }

    private static int idOf(ResultActions sent) throws Exception {
        return JsonPath.read(sent.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions staffReceive(Account account) throws Exception {
        return mvc.perform(post("/api/conversations/delivered").header("Authorization", account.bearer()));
    }

    private ResultActions staffSee(Account account, Visitor visitor, int messageId) throws Exception {
        return mvc.perform(post("/api/conversations/{id}/seen", visitor.conversationId())
                .header("Authorization", account.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"messageId\": %d}".formatted(messageId)));
    }

    private ResultActions customerGets(Visitor visitor, int messageId, boolean seen) throws Exception {
        return visitors.acknowledge(visitor, messageId, seen);
    }

    private void expectForCustomer(Visitor visitor, int delivered, int seen) throws Exception {
        expect(visitors.read(visitor), delivered, seen);
    }

    private void expectForStaff(Account account, Visitor visitor, int delivered, int seen) throws Exception {
        expect(mvc.perform(get("/api/conversations/{id}/messages", visitor.conversationId())
                .header("Authorization", account.bearer())), delivered, seen);
    }

    private static void expect(ResultActions read, int delivered, int seen) throws Exception {
        read.andExpect(jsonPath("$.receipts.delivered").value(delivered))
                .andExpect(jsonPath("$.receipts.seen").value(seen));
    }
}
