package com.shopdesk.knowledge;

import java.time.Instant;

/** Một dòng trong danh sách. Không có nội dung, để danh sách nhẹ dù tài liệu dài. */
public record DocumentSummary(Long id, String title, DocumentStatus status, Instant updatedAt) {
}
