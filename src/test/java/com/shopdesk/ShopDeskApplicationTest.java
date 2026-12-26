package com.shopdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ShopDeskApplicationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void startsAndConnectsToDatabase() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void undeclaredPathsRequireLogin() throws Exception {
        mvc.perform(get("/api/bat-ky")).andExpect(status().isUnauthorized());
    }
}
