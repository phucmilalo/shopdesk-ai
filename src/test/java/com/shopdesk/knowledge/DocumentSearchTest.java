package com.shopdesk.knowledge;

import java.util.List;
import java.util.stream.IntStream;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestDocuments;
import com.shopdesk.TestEmbeddings;
import com.shopdesk.knowledge.DocumentSearch.Passage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class DocumentSearchTest {

    @Autowired
    TestAccounts accounts;
    @Autowired
    TestDocuments documents;
    @Autowired
    TestEmbeddings embeddings;
    @Autowired
    DocumentSearch search;
    @Autowired
    DocumentIndexer indexer;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void repairEmbeddings() {
        embeddings.failing = false;
    }

    @Test
    void findsTheClosestPassageFirst() throws Exception {
        Account owner = accounts.registerOwner();
        documents.createReady(owner, "Giao hàng", "Đơn nội thành giao trong hai ngày");
        int returns = documents.createReady(owner, "Đổi trả", "Khách được đổi áo trong bảy ngày");

        List<Passage> found = search.search(shopId(owner), "đổi áo trong bao lâu");

        assertThat(found.getFirst())
                .isEqualTo(new Passage(returns, "Đổi trả", "Khách được đổi áo trong bảy ngày"));
    }

    @Test
    void neverReturnsDocumentsOfAnotherShop() throws Exception {
        Account ownerA = accounts.registerOwner();
        Account ownerB = accounts.registerOwner();
        documents.createReady(ownerA, "Giao hàng", "Giao trong hai ngày");
        documents.createReady(ownerB, "Đổi trả", "Khách được đổi áo trong bảy ngày");

        assertThat(search.search(shopId(ownerA), "Khách được đổi áo trong bảy ngày"))
                .extracting(Passage::title).containsExactly("Giao hàng");
    }

    @Test
    void returnsAtMostFourPassages() throws Exception {
        Account owner = accounts.registerOwner();
        for (int i = 0; i < 5; i++) {
            documents.createReady(owner, "Tài liệu " + i, "Đổi hàng trong bảy ngày");
        }

        assertThat(search.search(shopId(owner), "đổi hàng")).hasSize(4);
    }

    @Test
    void longDocumentIsSplitWithoutLosingAnySentence() throws Exception {
        Account owner = accounts.registerOwner();
        List<String> sentences = IntStream.rangeClosed(1, 400)
                .mapToObj(i -> "Điều " + i + ": khách được đổi sản phẩm lỗi trong " + i + " ngày kể từ lúc nhận hàng.")
                .toList();
        int id = documents.createReady(owner, "Quy định", String.join(" ", sentences));

        List<String> chunks = jdbc.queryForList(
                "SELECT content FROM vector_store WHERE metadata ->> 'document_id' = ?", String.class, "" + id);
        String all = String.join("\n", chunks);

        assertThat(chunks).hasSizeGreaterThan(5);
        assertThat(sentences).allSatisfy(sentence -> assertThat(all).contains(sentence));
    }

    @Test
    void editedDocumentReplacesItsOldPassages() throws Exception {
        Account owner = accounts.registerOwner();
        int id = documents.createReady(owner, "Đổi trả", "Đổi trong bảy ngày");

        documents.update(owner, id, "Đổi trả", "Đổi trong ba mươi ngày");
        documents.awaitStatus(owner, id, "READY");

        assertThat(search.search(shopId(owner), "đổi trong bảy ngày"))
                .extracting(Passage::content).containsExactly("Đổi trong ba mươi ngày");
    }

    @Test
    void deletedDocumentIsNoLongerFound() throws Exception {
        Account owner = accounts.registerOwner();
        int id = documents.createReady(owner, "Đổi trả", "Đổi trong bảy ngày");

        documents.delete(owner, id);

        assertThat(search.search(shopId(owner), "đổi trong bảy ngày")).isEmpty();
    }

    @Test
    void failedDocumentLosesItsOutdatedPassagesUntilARetrySucceeds() throws Exception {
        Account owner = accounts.registerOwner();
        int id = documents.createReady(owner, "Đổi trả", "Đổi trong bảy ngày");

        embeddings.failing = true;
        documents.update(owner, id, "Đổi trả", "Đổi trong ba ngày");
        documents.awaitStatus(owner, id, "FAILED");
        embeddings.failing = false;
        assertThat(search.search(shopId(owner), "đổi trong bảy ngày")).isEmpty();

        assertThat(documents.retry(owner, id)).isEqualTo(202);
        documents.awaitStatus(owner, id, "READY");
        assertThat(search.search(shopId(owner), "đổi trong ba ngày"))
                .extracting(Passage::content).containsExactly("Đổi trong ba ngày");
        assertThat(documents.retry(owner, id)).isEqualTo(409);
    }

    @Test
    void documentsLeftUnfinishedByARestartAreProcessed() throws Exception {
        Account owner = accounts.registerOwner();
        int id = documents.createReady(owner, "Đổi trả", "Đổi trong bảy ngày");
        jdbc.update("UPDATE documents SET status = 'PROCESSING' WHERE id = ?", id);

        indexer.resumeUnfinished();

        documents.awaitStatus(owner, id, "READY");
        assertThat(search.search(shopId(owner), "đổi trong bảy ngày")).hasSize(1);
    }

    private long shopId(Account owner) {
        return jdbc.queryForObject("SELECT shop_id FROM users WHERE email = ?", Long.class, owner.email());
    }
}
