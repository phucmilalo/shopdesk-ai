# ShopDesk AI

Dịch vụ web giúp nhiều shop online trả lời khách: chatbot trả lời trước dựa trên tài liệu của shop, nhân viên tiếp quản khi bot không chắc.

**Đang làm.** Hiện có: đăng ký, đăng nhập, quản lý nhân viên, quản lý tài liệu, nhập đơn hàng từ CSV, chatbot trả lời khách theo tài liệu và tra đơn hàng, bật tắt chatbot, chat trực tiếp giữa khách và nhân viên, tách dữ liệu từng shop.

Java 21, Spring Boot 4.2, Spring Security, Spring Data JPA, PostgreSQL, pgvector, Spring AI, Flyway, Testcontainers, GitHub Actions.

## Chạy trên máy

Chỉ cần Docker đang chạy:

```bash
cp .env.example .env
docker compose up --build
```

Muốn tài liệu được xử lý cho chatbot thì ghi khóa Gemini vào `GEMINI_API_KEY` trong `.env`. Gói miễn phí cho phép Google dùng nội dung gửi lên, nên chỉ dùng dữ liệu mẫu.

Khi sửa code thì chạy riêng database và ứng dụng cho nhanh (cần JDK 21):

```bash
docker compose up -d --wait db
./mvnw spring-boot:run
```

Trên Windows PowerShell, dùng `copy` thay cho `cp` và `.\mvnw.cmd` thay cho `./mvnw`.

Kiểm tra: mở http://localhost:8080/actuator/health, thấy `"status":"UP"` là được. Xem và gọi thử API tại http://localhost:8080/swagger-ui.html.

Mở http://localhost:8080 để tạo shop và đăng nhập. Bấm **Chép link chat** rồi mở link đó ở trình duyệt khác để nhắn tin như một khách hàng.

## Chạy trên server

Dùng `Dockerfile` có sẵn, đặt sau một proxy nhận HTTPS (Railway, Caddy...) và truyền cấu hình bằng biến môi trường. Ngoài các biến trong `.env.example` cần thêm:

```bash
DB_URL=jdbc:postgresql://<host>/<database>?sslmode=require
DB_USERNAME=<user>
# Để ứng dụng thấy IP thật của khách và WebSocket nhận trang https
SERVER_REQUEST_HEADER_FORWARDED_STRATEGY=web-server
SERVER_TOMCAT_REMOTEIP_REMOTEIPHEADER=X-Real-IP
```

Chỉ đặt hai biến cuối khi proxy luôn ghi đè `X-Real-IP`, `X-Forwarded-Proto` và `X-Forwarded-Host`. Thiếu proxy như vậy thì ai cũng giả được IP để vượt giới hạn đăng nhập.

## Test

```bash
./mvnw verify
```

Test chạy với PostgreSQL thật trong Docker, không cần bật database trước.

## Shop mẫu và đo chất lượng bot

Thư mục `samples` có một shop quần áo và một shop mỹ phẩm, dữ liệu bịa hoàn toàn. Nạp một shop vào ứng dụng đang chạy (`quan-ao` hoặc `my-pham`, cần JDK 21):

```bash
java src/test/java/com/shopdesk/SampleShops.java http://localhost:8080 quan-ao chu-shop@example.com
```

Hỏi bot 50 câu trong `samples/questions.yaml` bằng Gemini thật rồi chấm điểm. Cần khóa trong `.env`, tốn khoảng 80 lượt gọi và gần 10 phút, nên `./mvnw verify` không chạy phần này:

```bash
./mvnw test -Dtest=BotEvaluation
./mvnw test -Dtest=BotEvaluation -Dquestions=TL01,DH03
```

Trong PowerShell, đặt tham số có dấu phẩy trong ngoặc kép: `"-Dquestions=TL01,DH03"`. Kết quả nằm trong `target/bot-evaluation.txt`.
