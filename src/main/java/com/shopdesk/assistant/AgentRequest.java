package com.shopdesk.assistant;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Nhận ra tin nhắn đòi hoàn tiền, khiếu nại hoặc đòi gặp người.
 * So với chữ đã bỏ dấu, vì khách hay gõ không dấu. Câu lọt qua đây vẫn được dặn trong prompt để LLM chuyển.
 */
final class AgentRequest {

    /** Từ đệm được phép chen giữa. Không cho chen từ bất kỳ, vì "gặp lỗi khi nhân viên quét mã" không phải đòi gặp người. */
    private static final String FILLER =
            "( (voi|cho|den|toi|qua|lai|truc tiep|duoc|mot|1|ban|anh|chi|em|minh|ben|shop|bo phan))*";

    private static final String STAFF =
            " (nhan vien|nv|nguoi that|tu van vien|chu shop|chu cua hang|quan ly|admin)\\b";

    private static final String MY_MONEY = "( (lai|tra|cho|toi|minh|em|tui|toan bo|het|so|\\d+%))* (tien|coc)\\b";

    private static final Pattern PATTERN = Pattern.compile("\\b(" + String.join("|",
            // Đòi tiền. "Trả tiền cho shipper" là hỏi cách thanh toán, nên "trả tiền" phải kèm "lại" hoặc "cho tôi"
            "hoan" + MY_MONEY,
            "(tra|lay|doi) lai" + MY_MONEY,
            "tra (toi|minh|tui) tien\\b",
            "tra tien (lai\\b|cho (toi|minh|tui)\\b)",
            "refund", "boi thuong\\b(?! (xuyen|ngay))", // trừ "kem bôi thường xuyên"
            // Khiếu nại. "Lừa đảo" phải có từ đứng trước, để không nhầm với "áo lụa đào"
            "khieu (nai|lai)", "(shop|bi|do|bon) lua dao\\b", "bao cong an\\b",
            // Đòi gặp người
            "(gap|noi chuyen|chat|nhan tin|trao doi|lien he|ket noi|chuyen|can)" + FILLER + STAFF,
            "(gap|lien he|ket noi)" + FILLER + " tu van\\b",
            "(gap|noi chuyen|chat|trao doi)" + FILLER + " nguoi( (duoc|di|khong|ko|nao|ho tro|tu van)\\b|\\W*$)",
            "(nhan vien|nv|nguoi that|tu van vien|admin|chu shop) dau\\b",
            "co (nhan vien|nv|nguoi that) (nao )?(o do )?(khong|ko)\\b",
            "co ai (o do|o day|tra loi|ho tro|khong|ko)\\b",
            "khong (muon )?(noi chuyen|chat) voi (bot|may|robot)\\b") + ")");

    private AgentRequest() {
    }

    static boolean isIn(String message) {
        String plain = Normalizer.normalize(message.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replaceAll("\\s+", " ");
        return PATTERN.matcher(plain).find();
    }
}
