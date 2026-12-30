package com.shopdesk.assistant;

import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/** Tìm số điện thoại trong tin nhắn khách tự gõ. */
final class PhoneNumbers {

    /**
     * Số 10 hoặc 11 chữ số, bắt đầu bằng 0 hoặc 84, có thể cách nhau bằng dấu cách, chấm, gạch.
     * Dấu ? sau {9,10} để lấy số ngắn trước: "0901234567 1 áo" không bị đọc thành số có 11 chữ số.
     */
    private static final Pattern PHONE =
            Pattern.compile("(?<![\\p{L}\\d])(?:\\+?84|0)(?:[\\s.()-]*\\d){9,10}?(?!\\d)");

    private PhoneNumbers() {
    }

    static Optional<String> findLast(String text) {
        return PHONE.matcher(text).results().map(MatchResult::group).reduce((first, second) -> second);
    }
}
