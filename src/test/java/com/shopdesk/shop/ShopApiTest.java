package com.shopdesk.shop;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
    void onlyTheOwnerSwitchesTheBotOfTheirOwnShop() throws Exception {
        Account owner = accounts.registerOwner();
        Account agent = accounts.addAgent(owner);
        Account stranger = accounts.registerOwner();
        expectBotEnabled(owner, true);

        accounts.switchBot(agent, false).andExpect(status().isForbidden());
        expectBotEnabled(owner, true);

        accounts.switchBot(owner, false).andExpect(status().isNoContent());
        expectBotEnabled(owner, false);
        expectBotEnabled(stranger, true);

        accounts.switchBot(owner, true).andExpect(status().isNoContent());
        expectBotEnabled(owner, true);
    }

    @Test
    void switchingTheBotNeedsAnExplicitValue() throws Exception {
        Account owner = accounts.registerOwner();

        mvc.perform(put("/api/shop/bot").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());

        expectBotEnabled(owner, true);
    }

    private void expectBotEnabled(Account account, boolean expected) throws Exception {
        mvc.perform(get("/api/shop").header("Authorization", account.bearer()))
                .andExpect(jsonPath("$.botEnabled").value(expected));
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
