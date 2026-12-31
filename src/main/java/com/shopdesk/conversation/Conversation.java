package com.shopdesk.conversation;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Trạng thái chỉ đổi bằng câu UPDATE có điều kiện trong ConversationRepository, nên ở đây không có setter. */
@Entity
@Table(name = "conversations")
class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private Long shopId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 64, updatable = false)
    private String visitorTokenHash;

    @Enumerated(EnumType.STRING)
    private ConversationStatus status;

    private Long assignedTo;

    /** Đã từng chờ hoặc được nhân viên nhận. Đóng hội thoại rồi vẫn giữ, để thống kê. */
    private boolean handedOff;

    private int failedOrderLookups;

    private long deliveredToCustomer;
    private long seenByCustomer;
    private long deliveredToStaff;
    private long seenByStaff;

    @Column(updatable = false)
    private Instant createdAt = Instant.now();

    private Instant updatedAt = createdAt;

    protected Conversation() {
        // JPA cần constructor rỗng
    }

    Conversation(Long shopId, String visitorTokenHash, ConversationStatus status) {
        this.shopId = shopId;
        this.visitorTokenHash = visitorTokenHash;
        this.status = status;
        this.handedOff = status == ConversationStatus.WAITING;
    }

    Long getId() {
        return id;
    }

    Long getShopId() {
        return shopId;
    }

    boolean isAssignedTo(long userId) {
        return assignedTo != null && assignedTo == userId;
    }

    ConversationStatus getStatus() {
        return status;
    }

    Receipts getCustomerReceipts() {
        return new Receipts(deliveredToCustomer, seenByCustomer);
    }

    Receipts getStaffReceipts() {
        return new Receipts(deliveredToStaff, seenByStaff);
    }
}
