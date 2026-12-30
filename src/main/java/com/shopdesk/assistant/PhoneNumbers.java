package com.shopdesk.assistant;

import java.text.Normalizer;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Tìm và che số điện thoại trong tin nhắn khách tự gõ. Khi không chắc thì che: bot hỏi lại còn hơn để lọt số.
 * shortcut: không nhận ra số thiếu số 0 đầu (901234567), số có chữ (o901..., "không chín..."), số nước ngoài, số
 * bị tách ra nhiều tin, và số viết rời dính sau "5/" vì giống ngày tháng. Cần bộ nhận diện riêng nếu dùng cho khách thật.
 */
final class PhoneNumbers {

    /** Giữa hai chữ số được có vài ký tự không phải chữ hay số. Gặp ", " hoặc "+84" thì đã sang một mục khác. */
    private static final String GAP = "(?:(?!,\\s|\\+84)[^\\p{L}\\d]){0,4}";

    private static final String PRICE = "[1-9]\\d{0,2}(?:[.,]\\d{3})+(?!\\d)";

    /** Không nuốt giá tiền đứng sau mã đơn, như "DH0123 350.000đ". */
    private static final String DIGIT = GAP + "(?!" + PRICE + "\\s?(?:đ|đồng|vnđ|vnd)(?!\\p{L}))\\d";

    /**
     * Số 10 hoặc 11 chữ số, bắt đầu bằng 0, 84, +84 hoặc 0084. Sau số 0 phải khác 0, nên "000" trong giá tiền không
     * bị nhận nhầm. "84 0901234567" thì chỉ lấy từ số 0, vì 84 có thể là mã đơn.
     * Dấu ? sau {8,9} để lấy số ngắn trước: "0901234567 1 áo" không bị đọc thành số có 11 chữ số.
     */
    private static final String PHONE_START = "(?:(?:\\+|00)" + GAP + "84" + GAP + "0?|840?|0)" + GAP + "[1-9]";
    private static final String PHONE = "(?<phone>" + PHONE_START + "(?:" + DIGIT + "){8,9}?(?!\\d))";

    /** Mã đơn đứng ngay trước một số đủ dài: "DH084 0901 234 567" không bị đọc thành số 084 0901 234. */
    private static final String ORDER_CODE = "(?:(?<=\\p{L})\\d{1,6}|(?<!\\d)\\d{3,6})(?=[^\\p{L}\\d]{1,3}"
            + PHONE_START + "(?:" + GAP + "\\d){8,9}(?!\\d))";

    /** Ngày và giờ được nhận ra trước số điện thoại, để "09/01/2027 10:30" không bị che. */
    private static final String DATE_OR_TIME = "\\d{1,2}(?:/(?:0?[1-9]|1[0-2])(?:/\\d{2,4})?(?!/?\\d)"
            + "|[.-]\\d{1,2}[.-]20\\d{2}(?!\\d)|:\\d{2}(?!:?\\d))";

    /** Che cả số dính liền chữ như "sđt0901234567", dù có thể che nhầm một mã đơn dài. */
    private static final Pattern MASKED = pattern("(?<!\\d)");

    /** Số dính liền chữ thường là mã đơn như DH0901234567, trừ khi chữ đó nói rõ là số điện thoại. */
    private static final Pattern SEARCHED = pattern("(?:(?<![\\p{L}\\d])|(?<=sđt|sdt|đt|số|zalo))");

    static final String MASK = "[số điện thoại]";

    private PhoneNumbers() {
    }

    static Optional<String> findLast(String text) {
        return SEARCHED.matcher(normalize(text)).results()
                .map(match -> match.group("phone")).filter(phone -> phone != null)
                .reduce((first, second) -> second);
    }

    static String mask(String text) {
        return MASKED.matcher(normalize(text))
                .replaceAll(match -> match.group("phone") == null ? match.group() : MASK);
    }

    private static Pattern pattern(String beforePhone) {
        return Pattern.compile("(?<!\\d)" + DATE_OR_TIME + "|" + ORDER_CODE + "|" + beforePhone + PHONE + "|(?<![\\d.,])" + PRICE,
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /** Đổi chữ số toàn khổ (０９０) và dấu cách đặc biệt về dạng thường. */
    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC);
    }
}
