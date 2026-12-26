package com.shopdesk.order;

import java.nio.charset.StandardCharsets;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OrderApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;

    @Test
    void correctRowsAreImportedEvenWhenOthersAreWrong() throws Exception {
        Account owner = accounts.registerOwner();

        importCsv(owner, "DH001,0901234567,PENDING", "DH002,sai-so,PENDING", "DH003,0901234567,DELIVERED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].line").value(3))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty());

        list(owner, "").andExpect(jsonPath("$.content[*].code", contains("DH003", "DH001")));
    }

    @Test
    void importingTheSameCodeAgainUpdatesTheOrder() throws Exception {
        Account owner = accounts.registerOwner();
        importCsv(owner, "DH001,0901234567,PENDING");

        importCsv(owner, "DH001,0907654321,SHIPPING").andExpect(jsonPath("$.imported").value(1));

        list(owner, "")
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].customerPhone").value("0907654321"))
                .andExpect(jsonPath("$.content[0].status").value("SHIPPING"));
    }

    @Test
    void shopsWithTheSameOrderCodeDoNotAffectEachOther() throws Exception {
        Account ownerA = accounts.registerOwner();
        Account ownerB = accounts.registerOwner();
        importCsv(ownerA, "DH001,0901234567,PENDING");

        importCsv(ownerB, "DH001,0907654321,CANCELLED");

        list(ownerA, "")
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].customerPhone").value("0901234567"))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"));
    }

    @Test
    void listIsFilteredByStatusAndSplitIntoPages() throws Exception {
        Account owner = accounts.registerOwner();
        importCsv(owner, "DH001,0901234567,PENDING", "DH002,0901234567,PENDING", "DH003,0901234567,PENDING",
                "DH004,0901234567,DELIVERED");

        list(owner, "?status=PENDING&size=2&page=1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].code", contains("DH001")))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));

        list(owner, "?status=LOST").andExpect(status().isBadRequest());
        list(owner, "?size=1000").andExpect(status().isBadRequest());
    }

    @Test
    void unreadableFileIsRejected() throws Exception {
        Account owner = accounts.registerOwner();

        mvc.perform(multipart("/api/orders/import").file("file", new byte[0]).header("Authorization", owner.bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void agentCannotManageOrders() throws Exception {
        Account agent = accounts.addAgent(accounts.registerOwner());

        list(agent, "").andExpect(status().isForbidden());
        importCsv(agent, "DH001,0901234567,PENDING").andExpect(status().isForbidden());
    }

    private ResultActions importCsv(Account account, String... rows) throws Exception {
        byte[] csv = ("code,customer_phone,status\n" + String.join("\n", rows)).getBytes(StandardCharsets.UTF_8);
        return mvc.perform(multipart("/api/orders/import").file("file", csv).header("Authorization", account.bearer()));
    }

    private ResultActions list(Account account, String query) throws Exception {
        return mvc.perform(get("/api/orders" + query).header("Authorization", account.bearer()));
    }
}
