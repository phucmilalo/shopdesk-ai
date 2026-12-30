package com.shopdesk;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.boot.test.context.TestComponent;

/** Thay cho Gemini: ghi lại những gì được gửi đi và trả lời theo kịch bản của từng test. */
@TestComponent
public class TestChatModel implements ChatModel {

    public final List<Prompt> sent = new CopyOnWriteArrayList<>();
    public volatile Function<Prompt, AssistantMessage> script;

    /** Cùng loại với bản thật, nếu không thì Spring AI bỏ qua phần gọi công cụ. */
    @Override
    public ChatOptions getOptions() {
        return GoogleGenAiChatOptions.builder().build();
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        sent.add(prompt);
        return new ChatResponse(List.of(new Generation(script.apply(prompt))));
    }
}
