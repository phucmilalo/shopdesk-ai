package com.shopdesk.knowledge;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/** Xử lý nền: cắt tài liệu thành đoạn, tạo embedding, thay các đoạn cũ. */
@Component
class DocumentIndexer {

    private static final Logger log = LoggerFactory.getLogger(DocumentIndexer.class);

    private final DocumentRepository documents;
    private final EmbeddingModel embeddingModel;
    private final VectorStore vectorStore;
    private final TransactionTemplate transaction;
    // Mặc định các đoạn từ 5 ký tự trở xuống bị bỏ, nên tài liệu "24/7" sẽ báo sẵn sàng mà bot không biết gì
    private final TokenTextSplitter splitter = TokenTextSplitter.builder().withMinChunkLengthToEmbed(0).build();

    // shortcut: một luồng để không gửi dồn dập khi gói miễn phí giới hạn lượt gọi, tăng lên khi tài liệu phải chờ lâu
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    DocumentIndexer(DocumentRepository documents, EmbeddingModel embeddingModel, VectorStore vectorStore,
            TransactionTemplate transaction) {
        this.documents = documents;
        this.embeddingModel = embeddingModel;
        this.vectorStore = vectorStore;
        this.transaction = transaction;
    }

    /** Chạy sau khi commit, nên luồng nền chắc chắn đọc được nội dung mới. */
    @TransactionalEventListener
    void onDocumentChanged(DocumentChanged event) {
        worker.execute(() -> index(event.documentId()));
    }

    /** Hàng chờ nằm trong bộ nhớ, nên tài liệu đang dở lúc tắt máy phải được làm lại. */
    @EventListener(ApplicationReadyEvent.class)
    void resumeUnfinished() {
        documents.findIdsByStatus(DocumentStatus.PROCESSING).forEach(id -> worker.execute(() -> index(id)));
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }

    private void index(long id) {
        Document document = documents.findById(id).orElse(null);
        if (document == null || document.getStatus() != DocumentStatus.PROCESSING) {
            return;
        }
        try {
            // Gọi Gemini trước, ngoài transaction, để không giữ kết nối database trong lúc chờ
            List<EmbeddedDocument> chunks = embed(document);
            finish(document, DocumentStatus.READY, chunks);
        } catch (RuntimeException e) {
            if (worker.isShutdown()) {
                return; // để nguyên PROCESSING, lần khởi động sau sẽ làm lại
            }
            log.warn("Không tạo được embedding cho tài liệu {}", id, e);
            finish(document, DocumentStatus.FAILED, List.of());
        }
    }

    private List<EmbeddedDocument> embed(Document document) {
        List<String> chunks = splitter.split(new org.springframework.ai.document.Document(document.getContent()))
                .stream().map(org.springframework.ai.document.Document::getText).toList();
        // Kèm tiêu đề, vì đoạn ở giữa tài liệu thường không nhắc lại nó đang nói về việc gì
        List<float[]> vectors = embeddingModel.embed(
                chunks.stream().map(chunk -> document.getTitle() + "\n" + chunk).toList());
        Map<String, Object> metadata = Map.of("shop_id", document.getShopId(),
                "document_id", document.getId(), "title", document.getTitle());
        return IntStream.range(0, chunks.size())
                .mapToObj(i -> new EmbeddedDocument(
                        new org.springframework.ai.document.Document(chunks.get(i), metadata), vectors.get(i)))
                .toList();
    }

    /**
     * Đổi trạng thái và thay đoạn cũ cùng lúc. Nếu tài liệu đã bị sửa hoặc xóa trong khi chờ Gemini thì bỏ kết quả này.
     * Khi lỗi vẫn xóa đoạn cũ: thà bot không biết còn hơn trả lời theo chính sách đã đổi.
     */
    private void finish(Document document, DocumentStatus status, List<EmbeddedDocument> chunks) {
        transaction.executeWithoutResult(tx -> {
            if (documents.finishProcessing(document.getId(), document.getUpdatedAt(), status) == 1) {
                deleteChunks(document.getId());
                vectorStore.upsert(chunks);
            }
        });
    }

    void deleteChunks(long documentId) {
        vectorStore.delete(new FilterExpressionBuilder().eq("document_id", documentId).build());
    }
}
