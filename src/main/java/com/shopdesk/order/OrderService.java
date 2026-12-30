package com.shopdesk.order;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.shopdesk.common.CurrentShop;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    /** Một câu lệnh vừa thêm vừa cập nhật, nên hai lần nhập cùng lúc cũng không tạo đơn trùng. */
    private static final String UPSERT = """
            INSERT INTO orders (shop_id, code, customer_phone, status) VALUES (?, ?, ?, ?)
            ON CONFLICT (shop_id, code) DO UPDATE
            SET customer_phone = excluded.customer_phone, status = excluded.status, updated_at = now()
            """;

    private final OrderRepository orders;
    private final JdbcTemplate jdbc;
    private final CurrentShop currentShop;

    OrderService(OrderRepository orders, JdbcTemplate jdbc, CurrentShop currentShop) {
        this.orders = orders;
        this.jdbc = jdbc;
        this.currentShop = currentShop;
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> list(OrderStatus status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("id").descending());
        long shopId = currentShop.shopId();
        Page<Order> found = status == null
                ? orders.findByShopId(shopId, pageable)
                : orders.findByShopIdAndStatus(shopId, status, pageable);
        return found.map(OrderResponse::from);
    }

    /** Tra đơn cho khách. Khách không đăng nhập nên shopId do nơi gọi truyền vào, lấy từ hội thoại. */
    @Transactional(readOnly = true)
    public Optional<OrderResponse> find(long shopId, String code, String phone) {
        return orders.findFirstByShopIdAndCodeIgnoreCaseAndCustomerPhoneOrderByIdDesc(
                shopId, code.strip(), OrderCsv.normalizePhone(phone)).map(OrderResponse::from);
    }

    @Transactional
    public ImportResult importCsv(String content) {
        OrderCsv csv = OrderCsv.parse(content);
        long shopId = currentShop.shopId();
        // Luôn khóa các dòng theo cùng thứ tự, để hai lần nhập cùng lúc không chờ nhau mãi (deadlock).
        // Mã bị lặp trong file vẫn giữ thứ tự cũ, nên dòng nằm sau được dùng.
        List<Object[]> batch = csv.rows().stream()
                .sorted(Comparator.comparing(OrderCsv.Row::code))
                .map(row -> new Object[] {shopId, row.code(), row.customerPhone(), row.status().name()})
                .toList();
        jdbc.batchUpdate(UPSERT, batch);
        return new ImportResult(batch.size(), csv.errors());
    }
}
