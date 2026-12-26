package com.shopdesk.shop;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ShopApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;

    @Test
    void agentGetsTheKeyThatOpensTheChatPage() throws Exception {
        Account agent = accounts.addAgent(accounts.registerOwner());
        String body = mvc.perform(get("/api/shop").header("Authorization", agent.bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get("/api/public/shops/{key}", JsonPath.<String>read(body, "$.publicKey")))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"name\": \"Shop test\"}"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void pagesArePublicButShopInfoIsNot() throws Exception {
        for (String page : List.of("/", "/index.html", "/login.html", "/chat.html")) {
            mvc.perform(get(page))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")));
        }
        mvc.perform(get("/js/chat.js")).andExpect(status().isOk());
        mvc.perform(get("/api/shop")).andExpect(status().isUnauthorized());
    }
}
