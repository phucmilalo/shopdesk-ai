package com.shopdesk.auth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.shopdesk.TestAccounts.PASSWORD;
import static com.shopdesk.TestAccounts.from;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Mỗi test dùng địa chỉ IP riêng, vì số lần thử được đếm chung cho cả ứng dụng. */
@IntegrationTest
class AuthLimitTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;

    @Test
    void tenWrongPasswordsBlockThatAddressButNotOthers() throws Exception {
        Account owner = accounts.registerOwner();
        for (int i = 0; i < 10; i++) {
            assertThat(login("10.0.0.1", owner.email(), "sai-mat-khau")).isEqualTo(401);
        }

        assertThat(login("10.0.0.1", owner.email(), PASSWORD)).isEqualTo(429);
        assertThat(login("10.0.0.2", owner.email(), PASSWORD)).isEqualTo(200);
    }

    @Test
    void simultaneousWrongPasswordsCannotPassTheLimit() throws Exception {
        String email = TestAccounts.uniqueEmail();
        List<Callable<Integer>> guesses = Collections.nCopies(20, () -> login("10.0.0.3", email, "sai-mat-khau"));

        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (Future<Integer> result : pool.invokeAll(guesses)) {
                statuses.add(result.get());
            }
        }

        assertThat(statuses).containsOnly(401, 429);
        assertThat(Collections.frequency(statuses, 401)).isEqualTo(10);
    }

    @Test
    void successfulLoginsAreNotCounted() throws Exception {
        Account owner = accounts.registerOwner();

        for (int i = 0; i < 11; i++) {
            assertThat(login("10.0.0.4", owner.email(), PASSWORD)).isEqualTo(200);
        }
    }

    @Test
    void eleventhRegistrationFromOneAddressIsBlocked() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(register("10.0.0.5")).isEqualTo(201);
        }

        assertThat(register("10.0.0.5")).isEqualTo(429);
        assertThat(register("10.0.0.6")).isEqualTo(201);
    }

    private int login(String address, String email, String password) throws Exception {
        return send("login", address, """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password));
    }

    private int register(String address) throws Exception {
        return send("register", address, """
                {"shopName": "Shop", "fullName": "Tên", "email": "%s", "password": "%s"}
                """.formatted(TestAccounts.uniqueEmail(), PASSWORD));
    }

    private int send(String action, String address, String body) throws Exception {
        return mvc.perform(post("/api/auth/" + action).with(from(address))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus();
    }
}
