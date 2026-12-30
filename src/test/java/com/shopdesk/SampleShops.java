package com.shopdesk;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Tạo một shop mẫu từ thư mục samples qua API, dùng chung cho bộ đo và cho bản online:
 * {@code java src/test/java/com/shopdesk/SampleShops.java <địa chỉ web> <quan-ao | my-pham> <email chủ shop>}.
 * Chỉ dùng thư viện có sẵn trong JDK để chạy được thẳng từ file nguồn như trên.
 */
public class SampleShops {

    public static final Map<String, String> NAMES = Map.of(
            "quan-ao", "Tủ Áo Cá Voi Nhỏ",
            "my-pham", "Mỹ phẩm Rêu Quýt");

    private static final Path FOLDER = Path.of("samples");
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !NAMES.containsKey(args[1])) {
            System.err.println("Cần 3 tham số: <địa chỉ web> <quan-ao | my-pham> <email chủ shop>");
            System.exit(2);
        }
        // Hỏi lúc chạy, để mật khẩu không nằm trong lịch sử lệnh. Git Bash không có console nên đọc thẳng từ bàn phím.
        System.out.println("Mật khẩu cho chủ shop mới (ít nhất 8 ký tự):");
        String password = System.console() == null
                ? new Scanner(System.in).nextLine() : new String(System.console().readPassword());
        String baseUrl = args[0].replaceFirst("/+$", "");
        String token = load(baseUrl, args[1], args[2], password);
        String shop = send(request(baseUrl, "/api/shop", token).GET());
        System.out.println("Xong. Link chat: " + baseUrl + "/chat.html?shop=" + field(shop, "publicKey"));
    }

    /**
     * Đăng ký chủ shop mới rồi nạp tài liệu và đơn hàng. Trả về access token.
     * shortcut: lỗi giữa chừng thì shop bị nạp dở, chạy lại phải dùng email khác.
     */
    public static String load(String baseUrl, String folder, String email, String password) throws Exception {
        String registered = send(json(request(baseUrl, "/api/auth/register", null), Map.of(
                "shopName", NAMES.get(folder), "fullName", "Chủ shop mẫu", "email", email, "password", password)));
        String token = field(registered, "accessToken");
        for (Map.Entry<String, String> document : documents(folder).entrySet()) {
            send(json(request(baseUrl, "/api/documents", token),
                    Map.of("title", document.getKey(), "content", document.getValue())));
        }
        String imported = send(request(baseUrl, "/api/orders/import", token)
                .header("Content-Type", "multipart/form-data; boundary=shopdesk")
                .POST(BodyPublishers.ofString("""
                        --shopdesk\r
                        Content-Disposition: form-data; name="file"; filename="orders.csv"\r
                        Content-Type: text/csv\r
                        \r
                        %s\r
                        --shopdesk--\r
                        """.formatted(Files.readString(FOLDER.resolve(folder).resolve("orders.csv"))))));
        if (!imported.contains("\"errors\":[]")) {
            throw new IOException("Có đơn hàng không nhập được: " + imported);
        }
        return token;
    }

    /** Tiêu đề là dòng đầu của file, nội dung là phần còn lại. */
    public static Map<String, String> documents(String folder) throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.list(FOLDER.resolve(folder).resolve("documents"))) {
            files = found.sorted().toList();
        }
        Map<String, String> documents = new LinkedHashMap<>();
        for (Path file : files) {
            // Git trên Windows đổi xuống dòng thành CRLF
            String[] parts = Files.readString(file).replace("\r\n", "\n").split("\n", 2);
            documents.put(parts[0].strip(), parts[1].strip());
        }
        return documents;
    }

    private static HttpRequest.Builder request(String baseUrl, String path, String token) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path));
        return token == null ? request : request.header("Authorization", "Bearer " + token);
    }

    private static HttpRequest.Builder json(HttpRequest.Builder request, Map<String, String> body) {
        String fields = String.join(",", body.entrySet().stream()
                .map(entry -> quote(entry.getKey()) + ":" + quote(entry.getValue())).toList());
        return request.header("Content-Type", "application/json").POST(BodyPublishers.ofString("{" + fields + "}"));
    }

    private static String quote(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\t", "\\t") + '"';
    }

    private static String send(HttpRequest.Builder request) throws IOException, InterruptedException {
        var response = HTTP.send(request.build(), BodyHandlers.ofString());
        if (response.statusCode() >= 300) {
            throw new IOException("%s trả về %d: %s".formatted(
                    response.uri().getPath(), response.statusCode(), response.body()));
        }
        return response.body();
    }

    private static String field(String json, String name) {
        Matcher matcher = Pattern.compile('"' + name + "\":\"([^\"]+)\"").matcher(json);
        if (!matcher.find()) {
            throw new IllegalStateException("Máy chủ không trả về " + name);
        }
        return matcher.group(1);
    }
}
