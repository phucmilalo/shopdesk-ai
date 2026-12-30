package com.shopdesk;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.test.context.TestComponent;

/** Thay cho Gemini: mỗi từ cộng 1 vào một ô của vector, nên hai đoạn càng nhiều từ chung thì càng gần nhau. */
@TestComponent
public class TestEmbeddings implements EmbeddingModel {

    /** Đặt true để giả lập Gemini lỗi. */
    public volatile boolean failing;

    public final List<String> sent = new CopyOnWriteArrayList<>();

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        if (failing) {
            throw new IllegalStateException("Gemini lỗi (giả lập)");
        }
        List<String> texts = request.getInstructions();
        sent.addAll(texts);
        return new EmbeddingResponse(IntStream.range(0, texts.size())
                .mapToObj(i -> new Embedding(vector(texts.get(i)), i))
                .toList());
    }

    @Override
    public float[] embed(Document document) {
        return vector(document.getText());
    }

    private static float[] vector(String text) {
        float[] vector = new float[768];
        for (String word : text.toLowerCase().split("[^\\p{L}\\d]+")) {
            vector[Math.floorMod(word.hashCode(), vector.length)]++;
        }
        return vector;
    }
}
