package com.shopdesk.assistant;

import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/** Tìm và che số điện thoại trong tin nhắn khách tự gõ. */
final class PhoneNumbers {

    /**
     * Số 10 hoặc 11 chữ số, bắt đầu bằng 0 hoặc 84, có thể cách nhau bằng dấu cách, chấm, gạch.
     * Dấu ? sau {9,10} để lấy số ngắn trước: "0901234567 1 áo" không bị đọc thành số có 11 chữ số.
     */
    private static final Pattern PHONE =
            Pattern.compile("(?<![\\p{L}\\d])(?:\\+?84|0)(?:[\\s.()-]*\\d){9,10}?(?!\\d)");

    /** Che cả số dính liền chữ như "sđt0901234567": thà che nhầm một mã đơn còn hơn để lọt số điện thoại. */
    private static final Pattern MASKED = Pattern.compile(PHONE.pattern().replace("\\p{L}", ""));

    static final String MASK = "[số điện thoại]";

    private PhoneNumbers() {
    }

    static Optional<String> findLast(String text) {
        return PHONE.matcher(text).results().map(MatchResult::group).reduce((first, second) -> second);
    }

    static String mask(String text) {
        return MASKED.matcher(text).replaceAll(MASK);
    }
}
