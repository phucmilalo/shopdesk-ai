package com.shopdesk;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** Chạy cả ứng dụng với PostgreSQL thật trong Docker. Mọi test dùng chung một database nên phải tự tạo dữ liệu riêng. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT, // WebSocket cần máy chủ thật, MockMvc không đủ
        properties = {
                "shopdesk.auth.jwt-secret=khoa-chi-dung-cho-test-0123456789abcdef",
                // Test không gọi Gemini, dùng TestEmbeddings và TestChatModel
                "spring.ai.model.embedding.text=none", "spring.ai.model.chat=none",
                // Máy đang có Client ID thật trong .env thì test vẫn chạy như chưa có
                "shopdesk.auth.google.client-id="
        })
@AutoConfigureMockMvc
@Import({TestDatabase.class, TestAccounts.class, TestVisitors.class, TestEmbeddings.class,
        TestChatModel.class, TestDocuments.class})
public @interface IntegrationTest {
}
