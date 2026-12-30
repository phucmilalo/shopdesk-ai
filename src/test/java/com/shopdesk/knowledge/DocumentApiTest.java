package com.shopdesk.knowledge;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestDocuments;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class DocumentApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    TestDocuments documents;

    @Test
    void ownerCreatesReadsUpdatesAndDeletesADocument() throws Exception {
        Account owner = accounts.registerOwner();
        int id = create(owner, "Đổi trả", "Đổi trong 7 ngày");
        documents.awaitStatus(owner, id, "READY");

        send(owner, get("/api/documents/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Đổi trả"))
                .andExpect(jsonPath("$.content").value("Đổi trong 7 ngày"))
                .andExpect(jsonPath("$.status").value("READY"));

        send(owner, put("/api/documents/{id}", id), "Đổi hàng", "Đổi trong 14 ngày")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"));
        send(owner, get("/api/documents/{id}", id))
                .andExpect(jsonPath("$.title").value("Đổi hàng"))
                .andExpect(jsonPath("$.content").value("Đổi trong 14 ngày"));

        send(owner, delete("/api/documents/{id}", id)).andExpect(status().isNoContent());
        send(owner, get("/api/documents/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void listShowsOnlyDocumentsOfTheOwnShopWithoutTheirContent() throws Exception {
        Account ownerA = accounts.registerOwner();
        create(ownerA, "Tài liệu A", "Nội dung A");
        create(accounts.registerOwner(), "Tài liệu B", "Nội dung B");

        send(ownerA, get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Tài liệu A"))
                .andExpect(jsonPath("$[0].content").doesNotExist());
    }

    @Test
    void documentOfAnotherShopIsNotFound() throws Exception {
        Account ownerA = accounts.registerOwner();
        Account ownerB = accounts.registerOwner();
        int id = create(ownerB, "Của shop B", "Nội dung");

        send(ownerA, get("/api/documents/{id}", id)).andExpect(status().isNotFound());
        send(ownerA, put("/api/documents/{id}", id), "Bị sửa", "Bị sửa").andExpect(status().isNotFound());
        send(ownerA, delete("/api/documents/{id}", id)).andExpect(status().isNotFound());
        send(ownerA, post("/api/documents/{id}/retry", id)).andExpect(status().isNotFound());

        send(ownerB, get("/api/documents/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Của shop B"));
    }

    @Test
    void missingTitleIsRejected() throws Exception {
        send(accounts.registerOwner(), post("/api/documents"), " ", "Nội dung")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());
    }

    @Test
    void agentCannotManageDocuments() throws Exception {
        Account agent = accounts.addAgent(accounts.registerOwner());

        send(agent, get("/api/documents")).andExpect(status().isForbidden());
        send(agent, post("/api/documents"), "Tiêu đề", "Nội dung").andExpect(status().isForbidden());
    }

    private int create(Account account, String title, String content) throws Exception {
        String body = send(account, post("/api/documents"), title, content)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions send(Account account, MockHttpServletRequestBuilder request, String title, String content)
            throws Exception {
        return send(account, request.contentType(MediaType.APPLICATION_JSON).content("""
                {"title": "%s", "content": "%s"}
                """.formatted(title, content)));
    }

    private ResultActions send(Account account, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", account.bearer()));
    }
}
