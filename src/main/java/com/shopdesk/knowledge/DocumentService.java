package com.shopdesk.knowledge;

import java.util.List;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DocumentService {

    private final DocumentRepository documents;
    private final CurrentShop currentShop;

    DocumentService(DocumentRepository documents, CurrentShop currentShop) {
        this.documents = documents;
        this.currentShop = currentShop;
    }

    public List<DocumentSummary> list() {
        return documents.findByShopIdOrderByIdDesc(currentShop.shopId());
    }

    public DocumentResponse get(long id) {
        return DocumentResponse.from(find(id));
    }

    @Transactional
    public DocumentResponse create(DocumentRequest request) {
        Document document = new Document(currentShop.shopId(), request.title().strip(), request.content());
        return DocumentResponse.from(documents.save(document));
    }

    @Transactional
    public DocumentResponse update(long id, DocumentRequest request) {
        Document document = find(id);
        // Không cần gọi save: Hibernate tự UPDATE entity đã đổi khi transaction kết thúc
        document.update(request.title().strip(), request.content());
        return DocumentResponse.from(document);
    }

    @Transactional
    public void delete(long id) {
        if (documents.deleteByIdAndShopId(id, currentShop.shopId()) == 0) {
            throw notFound();
        }
    }

    private Document find(long id) {
        return documents.findByIdAndShopId(id, currentShop.shopId()).orElseThrow(DocumentService::notFound);
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy tài liệu");
    }
}
