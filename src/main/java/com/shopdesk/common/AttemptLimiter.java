package com.shopdesk.common;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Giới hạn số lần thử của từng khóa (ở đây là địa chỉ IP) trong một khoảng thời gian.
 * Hết khoảng thời gian thì xóa cả bảng đếm, nên bộ nhớ không phình mãi.
 */
// shortcut: đếm trong bộ nhớ nên chỉ đúng với một máy chủ và mất khi khởi động lại, cần chỗ đếm chung khi chạy nhiều máy
public class AttemptLimiter {

    private final int max;
    private final Duration window;
    private final Map<String, Integer> counts = new HashMap<>();
    private Instant resetAt = Instant.MIN;

    public AttemptLimiter(int max, Duration window) {
        this.max = max;
        this.window = window;
    }

    /** Tính một lần thử. Trả về false nếu đã hết lượt. */
    public synchronized boolean tryAcquire(String key, Instant now) {
        if (!now.isBefore(resetAt)) {
            counts.clear();
            resetAt = now.plus(window);
        }
        if (counts.getOrDefault(key, 0) >= max) {
            return false;
        }
        counts.merge(key, 1, Integer::sum);
        return true;
    }

    /** Trả lại một lần đã tính. */
    public synchronized void release(String key) {
        counts.computeIfPresent(key, (k, count) -> count > 1 ? count - 1 : null);
    }
}
