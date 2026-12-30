package com.shopdesk;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tạo tài khoản qua API thật, để test đi đúng đường mà người dùng đi. */
@TestComponent
public class TestAccounts {

    public static final String PASSWORD = "mat-khau-test";

    public record Account(String email, String accessToken, Cookie refreshCookie) {

        public String bearer() {
            return "Bearer " + accessToken;
        }
    }

    private final MockMvc mvc;

    TestAccounts(MockMvc mvc) {
        this.mvc = mvc;
    }

    public static String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    /** Giả lập request gửi từ một địa chỉ IP. */
    public static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    public Account registerOwner() throws Exception {
        String email = uniqueEmail();
        return account(email, mvc.perform(post("/api/auth/register")
                        // Các test tạo nhiều shop hơn mức cho phép của một địa chỉ
                        .with(from(email))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopName": "Shop test", "fullName": "Chủ shop", "email": "%s", "password": "%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse());
    }

    /** Cho test về chat với nhân viên: hội thoại mới vào thẳng hàng chờ, bot không chen vào. */
    public Account registerOwnerWithoutBot() throws Exception {
        Account owner = registerOwner();
        switchBot(owner, false).andExpect(status().isNoContent());
        return owner;
    }

    public ResultActions switchBot(Account account, boolean enabled) throws Exception {
        return mvc.perform(put("/api/shop/bot")
                .header("Authorization", account.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\": %s}".formatted(enabled)));
    }

    public Account addAgent(Account owner) throws Exception {
        String email = uniqueEmail();
        mvc.perform(post("/api/staff")
                        .header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "Nhân viên", "email": "%s", "password": "%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated());
        return login(email);
    }

    public Account login(String email) throws Exception {
        return account(email, mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse());
    }

    private static Account account(String email, MockHttpServletResponse response) throws Exception {
        return new Account(email,
                JsonPath.read(response.getContentAsString(), "$.accessToken"),
                response.getCookie("refresh_token"));
    }
}
