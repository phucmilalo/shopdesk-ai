package com.shopdesk.assistant;

import com.google.genai.Client;
import org.junit.jupiter.api.Test;
import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiChatAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiConfigTest {

    /** Từng hỏng: client nhận nguyên chữ "${...}" làm khóa, và mọi test dùng Gemini giả vẫn xanh. */
    @Test
    void clientGetsTheRealKey() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        ToolCallingAutoConfiguration.class, GoogleGenAiChatAutoConfiguration.class))
                .withUserConfiguration(GeminiConfig.class)
                .withPropertyValues("GEMINI_API_KEY=khoa-gia", "spring.ai.google.genai.api-key=${GEMINI_API_KEY}")
                .run(context -> assertThat(context.getBean(Client.class).apiKey()).isEqualTo("khoa-gia"));
    }
}
