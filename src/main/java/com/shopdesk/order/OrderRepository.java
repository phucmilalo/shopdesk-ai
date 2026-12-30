package com.shopdesk.order;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface OrderRepository extends JpaRepository<Order, Long> {

    Page<Order> findByShopId(Long shopId, Pageable pageable);

    Page<Order> findByShopIdAndStatus(Long shopId, OrderStatus status, Pageable pageable);

    /** Lấy dòng đầu tiên, vì shop có thể có cả đơn "dh1" và "DH1". */
    Optional<Order> findFirstByShopIdAndCodeIgnoreCaseAndCustomerPhoneOrderByIdDesc(
            Long shopId, String code, String customerPhone);
}
