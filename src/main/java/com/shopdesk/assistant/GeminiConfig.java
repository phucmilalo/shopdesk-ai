package com.shopdesk.assistant;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import org.springframework.ai.google.genai.embedding.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
class GeminiConfig {

    /**
     * Giống client Spring AI tự tạo, thêm giới hạn 20 giây: quá thì báo lỗi để chuyển khách cho nhân viên.
     * SDK mặc định thử tới 5 lần và tính 20 giây cho từng lần, nên phải tắt thử lại thì giới hạn mới đúng.
     * Lấy khóa từ Environment chứ không dùng @Value: Spring AI tạo bean này khi còn đang đọc cấu hình,
     * lúc đó @Value chưa thay được ${...} bằng giá trị thật.
     */
    @Bean
    Client googleGenAiClient(Environment environment) {
        return Client.builder().apiKey(environment.getRequiredProperty("spring.ai.google.genai.api-key"))
                .httpOptions(HttpOptions.builder().apiVersion("v1beta").timeout(20_000)
                        .retryOptions(HttpRetryOptions.builder().attempts(1).build()).build())
                .build();
    }

    /** Embedding dùng chung client trên. Client Spring AI tự tạo cho embedding không có giới hạn thời gian. */
    @Bean
    GoogleGenAiEmbeddingConnectionDetails embeddingConnection(Client client) {
        return GoogleGenAiEmbeddingConnectionDetails.builder().genAiClient(client).build();
    }
}
