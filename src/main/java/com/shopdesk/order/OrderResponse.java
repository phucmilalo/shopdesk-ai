package com.shopdesk.order;

import java.time.Instant;

public record OrderResponse(long id, String code, String customerPhone, OrderStatus status, Instant updatedAt) {

    static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getCode(), order.getCustomerPhone(),
                order.getStatus(), order.getUpdatedAt());
    }
}
