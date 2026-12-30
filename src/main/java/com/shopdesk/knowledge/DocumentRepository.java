package com.shopdesk.knowledge;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Mọi truy vấn phục vụ request đều có shopId, nên tài liệu của shop khác giống như không tồn tại.
 * Hai truy vấn cuối chỉ dành cho phần xử lý nền, chạy cho mọi shop.
 */
interface DocumentRepository extends JpaRepository<Document, Long> {

    /** Spring Data chỉ SELECT những cột có trong DocumentSummary. */
    List<DocumentSummary> findByShopIdOrderByIdDesc(Long shopId);

    Optional<Document> findByIdAndShopId(Long id, Long shopId);

    /** Viết câu DELETE để chạy ngay, không đợi tới lúc commit: phải khóa tài liệu trước khi xóa các đoạn của nó. */
    @Modifying
    @Query("DELETE FROM Document d WHERE d.id = :id AND d.shopId = :shopId")
    int deleteByIdAndShopId(Long id, Long shopId);

    @Query("SELECT d.id FROM Document d WHERE d.status = :status ORDER BY d.id")
    List<Long> findIdsByStatus(DocumentStatus status);

    /** Trả về 0 nếu tài liệu đã bị sửa, bị xóa hoặc đã xử lý xong. */
    @Modifying
    @Query("""
            UPDATE Document d SET d.status = :status
            WHERE d.id = :id AND d.updatedAt = :updatedAt AND d.status = PROCESSING
            """)
    int finishProcessing(Long id, Instant updatedAt, DocumentStatus status);
}
