package com.shopdesk.knowledge;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Mọi truy vấn đều có shopId, nên tài liệu của shop khác giống như không tồn tại. */
interface DocumentRepository extends JpaRepository<Document, Long> {

    /** Spring Data chỉ SELECT những cột có trong DocumentSummary. */
    List<DocumentSummary> findByShopIdOrderByIdDesc(Long shopId);

    Optional<Document> findByIdAndShopId(Long id, Long shopId);

    long deleteByIdAndShopId(Long id, Long shopId);
}
