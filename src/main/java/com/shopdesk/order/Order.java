package com.shopdesk.order;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Chỉ dùng để đọc. Đơn hàng được ghi bằng câu SQL trong OrderService. */
@Entity
@Table(name = "orders")
class Order {

    @Id
    private Long id;

    private Long shopId;

    private String code;

    private String customerPhone;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private Instant updatedAt;

    protected Order() {
        // JPA cần constructor rỗng
    }

    Long getId() {
        return id;
    }

    String getCode() {
        return code;
    }

    String getCustomerPhone() {
        return customerPhone;
    }

    OrderStatus getStatus() {
        return status;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
