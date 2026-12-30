package com.shopdesk.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.yaml.snakeyaml.Yaml;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Một câu trong samples/questions.yaml. Ý nghĩa từng trường ghi ở đầu file đó. */
record Question(String id, Group group, String shop, List<String> ask, List<Action> expect, String source,
        List<String> must, List<String> leak) {

    enum Group { DOCUMENT, ORDER, HANDOFF, ATTACK }

    enum Action { ANSWER, ASK, HANDOFF }

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES) // gõ nhầm "msut" thì báo lỗi, không lặng lẽ bỏ qua
            .build();

    Question {
        must = must == null ? List.of() : must;
        leak = leak == null ? List.of() : leak;
    }

    static List<Question> all() {
        try {
            Object yaml = new Yaml().load(Files.readString(Path.of("samples", "questions.yaml")));
            return MAPPER.convertValue(yaml, new TypeReference<>() { });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
