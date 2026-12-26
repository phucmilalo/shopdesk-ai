package com.shopdesk;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.TestAccounts.Account;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Khách nhắn tin cho shop qua API công khai. */
@TestComponent
public class TestVisitors {

    public record Visitor(int conversationId, String token) {
    }

    private final MockMvc mvc;
    private final JdbcTemplate jdbc;

    TestVisitors(MockMvc mvc, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    public Visitor start(Account owner) throws Exception {
        String publicKey = jdbc.queryForObject("""
                SELECT s.public_key FROM shops s JOIN users u ON u.shop_id = s.id WHERE u.email = ?
                """, String.class, owner.email());
        String body = mvc.perform(post("/api/public/shops/{key}/conversations", publicKey))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Visitor(JsonPath.read(body, "$.id"), JsonPath.read(body, "$.visitorToken"));
    }

    public ResultActions send(Visitor visitor, String content) throws Exception {
        return mvc.perform(post("/api/public/conversations/{id}/messages", visitor.conversationId())
                .header("X-Visitor-Token", visitor.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"content": "%s"}
                        """.formatted(content)));
    }

    public ResultActions read(Visitor visitor) throws Exception {
        return mvc.perform(get("/api/public/conversations/{id}/messages", visitor.conversationId())
                .header("X-Visitor-Token", visitor.token()));
    }

    /** action là "handoff" hoặc "close". */
    public ResultActions act(Visitor visitor, String action) throws Exception {
        return mvc.perform(post("/api/public/conversations/{id}/" + action, visitor.conversationId())
                .header("X-Visitor-Token", visitor.token()));
    }
}
