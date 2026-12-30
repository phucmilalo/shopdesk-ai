package com.shopdesk.knowledge;

import java.util.List;

import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

/** Tìm các đoạn tài liệu gần nghĩa với câu hỏi. */
@Service
public class DocumentSearch {

    private static final int MAX_PASSAGES = 4;

    public record Passage(long documentId, String title, String content) {
    }

    private final VectorStore vectorStore;

    DocumentSearch(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /**
     * Câu hỏi được gửi cho Gemini để tạo embedding, nên nơi gọi phải che số điện thoại trước và không gọi trong
     * transaction. shopId lấy từ hội thoại, vì khách không có JWT.
     */
    public List<Passage> search(long shopId, String question) {
        return vectorStore.similaritySearch(SearchRequest.builder()
                        .query(question)
                        .topK(MAX_PASSAGES)
                        .filterExpression(new FilterExpressionBuilder().eq("shop_id", shopId).build())
                        .build())
                .stream()
                .map(chunk -> new Passage(((Number) chunk.getMetadata().get("document_id")).longValue(),
                        (String) chunk.getMetadata().get("title"), chunk.getText()))
                .toList();
    }
}
