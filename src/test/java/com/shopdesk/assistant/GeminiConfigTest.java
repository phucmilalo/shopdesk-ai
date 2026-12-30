package com.shopdesk.assistant;

import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import com.google.genai.Client;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.google.genai.embedding.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiChatAutoConfiguration;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionAutoConfiguration;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiTextEmbeddingAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiConfigTest {

    private final ApplicationContextRunner app = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ToolCallingAutoConfiguration.class, GoogleGenAiChatAutoConfiguration.class,
                    GoogleGenAiEmbeddingConnectionAutoConfiguration.class,
                    GoogleGenAiTextEmbeddingAutoConfiguration.class))
            .withUserConfiguration(GeminiConfig.class)
            .withPropertyValues("GEMINI_API_KEY=khoa-gia", "spring.ai.google.genai.api-key=${GEMINI_API_KEY}",
                    "spring.ai.google.genai.embedding.api-key=${GEMINI_API_KEY}",
                    "spring.ai.google.genai.chat.model=gemini-3.5-flash-lite",
                    "spring.ai.google.genai.embedding.text.model=gemini-embedding-001");

    /** Từng hỏng: client nhận nguyên chữ "${...}" làm khóa, và mọi test dùng Gemini giả vẫn xanh. */
    @Test
    void clientGetsTheRealKey() {
        app.run(context -> assertThat(context.getBean(Client.class).apiKey()).isEqualTo("khoa-gia"));
    }

    /** Embedding từng dùng client riêng không có giới hạn thời gian: Gemini treo là mọi luồng của bot treo theo. */
    @Test
    void embeddingUsesTheClientThatHasATimeout() {
        app.run(context -> assertThat(context.getBean(GoogleGenAiEmbeddingConnectionDetails.class).getGenAiClient())
                .isSameAs(context.getBean(Client.class)));
    }

    /** SDK mặc định gửi lại 5 lần khi hết lượt, khách phải chờ gần nửa phút mới được chuyển cho nhân viên. */
    @Test
    void failedRequestsAreNotSentAgain() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        HttpServer gemini = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gemini.createContext("/", exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(429, -1);
            exchange.close();
        });
        gemini.start();
        Client.setDefaultBaseUrls(
                Optional.of("http://127.0.0.1:" + gemini.getAddress().getPort()), Optional.empty());
        try {
            app.run(context -> {
                assertThatThrownBy(() -> context.getBean(ChatModel.class).call("hỏi")).isNotNull();
                assertThat(requests.getAndSet(0)).isEqualTo(1);
                assertThatThrownBy(() -> context.getBean(EmbeddingModel.class).embed("hỏi")).isNotNull();
                assertThat(requests).hasValue(1);
            });
        } finally {
            Client.setDefaultBaseUrls(Optional.empty(), Optional.empty());
            gemini.stop(0);
        }
    }
}
