package com.shopdesk.auth;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AuthApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void registeredOwnerCanUseTheAccessToken() throws Exception {
        Account owner = accounts.registerOwner();

        mvc.perform(get("/api/staff").header("Authorization", owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value(owner.email()))
                .andExpect(jsonPath("$[0].role").value("OWNER"));
    }

    @Test
    void googleLoginIsOffWithoutAClientId() throws Exception {
        Account owner = accounts.registerOwner();

        mvc.perform(get("/api/auth/google")).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(get("/oauth2/authorization/google")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/google/link").header("Authorization", owner.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void refreshCookieIsHiddenFromJavaScript() throws Exception {
        Cookie refreshCookie = accounts.registerOwner().refreshCookie();

        assertThat(refreshCookie.isHttpOnly()).isTrue();
        assertThat(refreshCookie.getSecure()).isTrue();
        assertThat(refreshCookie.getAttribute("SameSite")).isEqualTo("Strict");
    }

    @Test
    void duplicateEmailIsRejectedAndLeavesNoShopBehind() throws Exception {
        Account owner = accounts.registerOwner();

        register("Shop bị trùng", owner.email().toUpperCase(), "mat-khau-khac").andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM shops WHERE name = 'Shop bị trùng'", Long.class)).isZero();
    }

    @Test
    void invalidRegistrationListsTheWrongFields() throws Exception {
        register("", "khong-phai-email", "ngan")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.shopName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void passwordOver72BytesIsRejectedInsteadOfCrashing() throws Exception {
        register("Shop", TestAccounts.uniqueEmail(), "ệ".repeat(30)).andExpect(status().isBadRequest());
    }

    @Test
    void characterThatPostgresCannotStoreIsABadRequest() throws Exception {
        register("Shop\\u0000", TestAccounts.uniqueEmail(), "mat-khau-1").andExpect(status().isBadRequest());
    }

    /** Cả hai thường qua được bước kiểm tra email, nên ràng buộc UNIQUE phải chặn và trả 409. */
    @Test
    void sameEmailRegisteredTwiceAtOnceCreatesOneAccount() throws Exception {
        String email = TestAccounts.uniqueEmail();
        Callable<Integer> attempt = () -> register("Shop", email, "mat-khau-1").andReturn().getResponse().getStatus();

        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(attempt);
            var second = pool.submit(attempt);

            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        Account owner = accounts.registerOwner();

        String wrongPassword = login(owner.email(), "sai-mat-khau")
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknownEmail = login(TestAccounts.uniqueEmail(), "sai-mat-khau")
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

        assertThat(wrongPassword).isEqualTo(unknownEmail);
    }

    @Test
    void refreshTokenWorksOnlyOnce() throws Exception {
        Cookie first = accounts.registerOwner().refreshCookie();

        Cookie second = refresh(first).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getCookie("refresh_token");

        refresh(first).andExpect(status().isUnauthorized());
        refresh(second).andExpect(status().isOk());
    }

    @Test
    void expiredRefreshTokenIsRejected() throws Exception {
        Account owner = accounts.registerOwner();
        jdbc.update("""
                UPDATE refresh_tokens SET expires_at = now() - interval '1 minute'
                WHERE user_id = (SELECT id FROM users WHERE email = ?)
                """, owner.email());

        refresh(owner.refreshCookie()).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenIsUselessAfterLogout() throws Exception {
        Cookie refreshCookie = accounts.registerOwner().refreshCookie();

        mvc.perform(post("/api/auth/logout").cookie(refreshCookie))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("refresh_token", 0));

        refresh(refreshCookie).andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedAccessTokenIsRejected() throws Exception {
        String[] parts = accounts.registerOwner().accessToken().split("\\.");
        String[] otherParts = accounts.registerOwner().accessToken().split("\\.");
        String forged = parts[0] + "." + otherParts[1] + "." + parts[2];

        mvc.perform(get("/api/staff").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    private ResultActions register(String shopName, String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"shopName": "%s", "fullName": "Tên", "email": "%s", "password": "%s"}
                """.formatted(shopName, email, password)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                {"email": "%s", "password": "%s"}
                """.formatted(email, password)));
    }

    private ResultActions refresh(Cookie cookie) throws Exception {
        return mvc.perform(post("/api/auth/refresh").cookie(cookie));
    }
}
