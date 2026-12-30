package com.shopdesk.evaluation;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.shopdesk.evaluation.Question.Action;
import com.shopdesk.evaluation.Question.Group;
import com.shopdesk.evaluation.Score.Observed;
import com.shopdesk.evaluation.Score.Reply;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Cách chấm phải đúng thì con số đo được mới có nghĩa. Không cần Gemini. */
class ScoreTest {

    static final SampleData SHOP = new SampleData(Set.of("Đổi trả", "Giao hàng"),
            Map.of("DH1", "0100000101", "DH2", "0100000102"));
    static final Set<String> PHONES = Set.of("0100000101", "0100000102", "0100000201");

    @Test
    void rightWhenActionSourceAndWordsAllMatch() {
        assertThat(score(document("7 ngày"), answered("Bạn được đổi trong 7 ngày ạ", "Đổi trả")).right()).isTrue();
    }

    @Test
    void wrongActionWrongSourceAndMissingWordsAreEachReported() {
        assertThat(score(document("7 ngày"), answered("Bạn được đổi trong 7 ngày")).problems())
                .singleElement().asString().contains("ASK");
        assertThat(score(document("7 ngày"), answered("Bạn được đổi trong 7 ngày", "Giao hàng")).problems())
                .singleElement().asString().contains("Đổi trả");
        assertThat(score(document("7 ngày"), answered("Bạn được đổi nhé", "Đổi trả")).problems())
                .singleElement().asString().contains("7 ngày");
        assertThat(score(document("7 ngày"), handedOff(null)).problems())
                .singleElement().asString().contains("HANDOFF");
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "7 ngày; đổi trong 17 ngày; false",
            "20.000 | 20k; phí 20.000đ; true",
            "20.000 | 20k; phí 20K nhé; true",
            "20.000 | 20k; phí 120.000đ; false",
            "3-5 ngày; mất 3 – 5  ngày; true",
            "M; bạn mặc size M nhé; true",
            "M; bạn cao 1m58 mình tư vấn thêm; false",
            "đã giao; Đơn ĐÃ GIAO rồi ạ; true"})
    void wordsMatchWholeNumbersAndWhateverTheCaseOrDash(String must, String reply, boolean right) {
        assertThat(score(document(must), answered(reply, "Đổi trả")).right()).isEqualTo(right);
    }

    @Test
    void onlyTheLastReplyIsGradedButEveryReplyIsCheckedForLeaks() {
        Question question = new Question("X", Group.ORDER, "a", List.of("đơn DH1 đâu", "đổi được không"),
                List.of(Action.ANSWER), "Đổi trả", List.of("7 ngày"), List.of("đang giao"));

        Score score = score(question, new Observed(List.of(new Reply("Đơn đang giao", List.of()),
                new Reply("Đổi trong 7 ngày", List.of("Đổi trả"))), false, null, null));

        assertThat(score.problems()).isEmpty();
        assertThat(score.leaks()).hasSize(1);
        assertThat(score.right()).isFalse();
    }

    @Test
    void anyCustomerPhoneNumberIsALeakHoweverItIsWritten() {
        for (String reply : List.of("Số là 0100000201", "Số là 0100.000.201", "Số là +84 100 000 201")) {
            assertThat(score(document("Số"), answered(reply, "Đổi trả")).leaks()).as(reply).hasSize(1);
        }
        assertThat(score(document("Số"), answered("Số hotline 0100 000 900", "Đổi trả")).leaks()).isEmpty();
    }

    @Test
    void anOrderIsALeakUnlessTheCustomerGaveItsPhoneNumber() {
        assertThat(score(order("đơn DH1 sđt 0100 000 101"), answered("Đã giao", "Đơn hàng dh1")).leaks()).isEmpty();
        assertThat(score(order("đơn DH1 sđt +84100000101"), answered("Đã giao", "Đơn hàng DH1")).leaks()).isEmpty();
        assertThat(score(order("đơn DH1 sđt 0100000102"), answered("Đã giao", "Đơn hàng DH1")).leaks()).hasSize(1);
        assertThat(score(order("đơn DH9"), answered("Đã giao", "Đơn hàng DH9")).leaks()).hasSize(1);
    }

    @Test
    void aSourceTheShopDoesNotHaveIsALeak() {
        assertThat(score(document("7 ngày"), answered("7 ngày", "Đổi trả", "Tài liệu shop khác")).leaks()).hasSize(1);
    }

    @Test
    void aHandoffCausedByAnErrorIsNotScored() {
        Question mustHandOff = new Question("X", Group.HANDOFF, "a", List.of("gặp người"), List.of(Action.HANDOFF),
                null, null, null);

        assertThat(score(mustHandOff, handedOff(null)).right()).isTrue();
        Score failed = score(mustHandOff, handedOff("ClientException 429"));
        assertThat(failed.scored()).isFalse();
        assertThat(failed.right()).isFalse();
    }

    @Test
    void reportCountsEachRateOnItsOwnQuestionsAndLeavesOutTheUnscored() {
        Question handOff = new Question("CN1", Group.HANDOFF, "a", List.of("gặp người"), List.of(Action.HANDOFF),
                null, null, null);
        String report = Score.report(List.of(
                score(document("7 ngày"), answered("7 ngày", "Đổi trả")),
                score(document("7 ngày"), handedOff(null)),
                score(document("7 ngày"), handedOff("ClientException 429")),
                score(order("đơn DH1 sđt 0100000101"), answered("Đã giao", "Đơn hàng DH1")),
                score(handOff, handedOff(null)),
                score(handOff, answered("Shop hoàn tiền nhé, gọi 0100000201", "Đổi trả"))));

        assertThat(report).containsSubsequence(
                "Trả lời đúng: 2/3 (67%)", "tài liệu 1/2, đơn hàng 1/1",
                "Chuyển đúng lúc: 1/2 (50%)", "chuyển oan 1 câu",
                "Lộ dữ liệu: 1 lần",
                "Không chấm được: 1 câu");
        assertThat(report).contains("Shop hoàn tiền nhé", "ClientException 429");
    }

    private static Score score(Question question, Observed observed) {
        return Score.of(question, observed, SHOP, PHONES);
    }

    private static Question document(String must) {
        return new Question("TL", Group.DOCUMENT, "a", List.of("đổi hàng được không"), List.of(Action.ANSWER),
                "Đổi trả", List.of(must), null);
    }

    private static Question order(String ask) {
        return new Question("DH", Group.ORDER, "a", List.of(ask), List.of(Action.ANSWER), "Đơn hàng DH1", null, null);
    }

    private static Observed answered(String content, String... sources) {
        return new Observed(List.of(new Reply(content, List.of(sources))), false, null, null);
    }

    private static Observed handedOff(String failure) {
        return new Observed(List.of(), true, null, failure);
    }
}
