package com.shopdesk;

import java.time.Duration;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.TestAccounts.Account;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chủ shop quản lý tài liệu qua API, có chờ phần xử lý nền. */
@TestComponent
public class TestDocuments {

    private final MockMvc mvc;

    TestDocuments(MockMvc mvc) {
        this.mvc = mvc;
    }

    public int createReady(Account owner, String title, String content) throws Exception {
        String body = mvc.perform(withBody(post("/api/documents"), title, content)
                        .header("Authorization", owner.bearer()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.id");
        awaitStatus(owner, id, "READY");
        return id;
    }

    public void update(Account owner, int id, String title, String content) throws Exception {
        mvc.perform(withBody(put("/api/documents/{id}", id), title, content).header("Authorization", owner.bearer()))
                .andExpect(status().isOk());
    }

    public void delete(Account owner, int id) throws Exception {
        mvc.perform(MockMvcRequestBuilders.delete("/api/documents/{id}", id).header("Authorization", owner.bearer())).andExpect(status().isNoContent());
    }

    public int retry(Account owner, int id) throws Exception {
        return mvc.perform(post("/api/documents/{id}/retry", id).header("Authorization", owner.bearer()))
                .andReturn().getResponse().getStatus();
    }

    public void awaitStatus(Account owner, int id, String expected) {
        await().atMost(Duration.ofSeconds(10)).until(() -> {
            String body = mvc.perform(get("/api/documents/{id}", id).header("Authorization", owner.bearer()))
                    .andReturn().getResponse().getContentAsString();
            return JsonPath.<String>read(body, "$.status");
        }, is(expected));
    }

    private static MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request,
            String title, String content) {
        return request.contentType(MediaType.APPLICATION_JSON).content("""
                {"title": "%s", "content": "%s"}
                """.formatted(title, content));
    }
}
