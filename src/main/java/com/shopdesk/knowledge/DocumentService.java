package com.shopdesk.knowledge;

import java.util.List;

import com.shopdesk.common.CurrentShop;
import com.shopdesk.common.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DocumentService {

    private final DocumentRepository documents;
    private final CurrentShop currentShop;
    private final DocumentIndexer indexer;
    private final ApplicationEventPublisher events;

    DocumentService(DocumentRepository documents, CurrentShop currentShop, DocumentIndexer indexer,
            ApplicationEventPublisher events) {
        this.documents = documents;
        this.currentShop = currentShop;
        this.indexer = indexer;
        this.events = events;
    }

    public List<DocumentSummary> list() {
        return documents.findByShopIdOrderByIdDesc(currentShop.shopId());
    }

    public DocumentResponse get(long id) {
        return DocumentResponse.from(find(id));
    }

    @Transactional
    public DocumentResponse create(DocumentRequest request) {
        Document document = documents.save(
                new Document(currentShop.shopId(), request.title().strip(), request.content()));
        events.publishEvent(new DocumentChanged(document.getId()));
        return DocumentResponse.from(document);
    }

    @Transactional
    public DocumentResponse update(long id, DocumentRequest request) {
        Document document = find(id);
        // Không cần gọi save: Hibernate tự UPDATE entity đã đổi khi transaction kết thúc
        document.update(request.title().strip(), request.content());
        events.publishEvent(new DocumentChanged(id));
        return DocumentResponse.from(document);
    }

    @Transactional
    public void retry(long id) {
        find(id).retry();
        events.publishEvent(new DocumentChanged(id));
    }

    @Transactional
    public void delete(long id) {
        if (documents.deleteByIdAndShopId(id, currentShop.shopId()) == 0) {
            throw notFound();
        }
        indexer.deleteChunks(id);
    }

    private Document find(long id) {
        return documents.findByIdAndShopId(id, currentShop.shopId()).orElseThrow(DocumentService::notFound);
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy tài liệu");
    }
}
