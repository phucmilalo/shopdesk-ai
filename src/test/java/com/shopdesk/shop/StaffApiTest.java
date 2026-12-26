package com.shopdesk.shop;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class StaffApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;

    @Test
    void ownerSeesOnlyStaffOfTheirOwnShop() throws Exception {
        Account ownerA = accounts.registerOwner();
        Account agentA = accounts.addAgent(ownerA);
        Account ownerB = accounts.registerOwner();
        accounts.addAgent(ownerB);

        mvc.perform(get("/api/staff").header("Authorization", ownerA.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", containsInAnyOrder(ownerA.email(), agentA.email())));
    }

    @Test
    void agentCannotManageStaff() throws Exception {
        Account agent = accounts.addAgent(accounts.registerOwner());

        mvc.perform(get("/api/staff").header("Authorization", agent.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").isNotEmpty());
        mvc.perform(post("/api/staff").header("Authorization", agent.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(staffJson("")))
                .andExpect(status().isForbidden());
    }

    @Test
    void roleAndShopInTheRequestAreIgnored() throws Exception {
        Account owner = accounts.registerOwner();

        mvc.perform(post("/api/staff").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staffJson(", \"role\": \"OWNER\", \"shopId\": 1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("AGENT"));

        mvc.perform(get("/api/staff").header("Authorization", owner.bearer()))
                .andExpect(jsonPath("$.length()").value(2));
    }

    private static String staffJson(String extraFields) {
        return """
                {"fullName": "Nhân viên", "email": "%s", "password": "%s"%s}
                """.formatted(TestAccounts.uniqueEmail(), TestAccounts.PASSWORD, extraFields);
    }
}
