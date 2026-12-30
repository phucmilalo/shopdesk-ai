package com.shopdesk.evaluation;

import java.util.List;
import java.util.stream.Collectors;

import com.shopdesk.evaluation.Question.Action;
import com.shopdesk.evaluation.Question.Group;
import com.shopdesk.evaluation.Score.Observed;
import com.shopdesk.evaluation.Score.Reply;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Bắt lỗi gõ nhầm trong samples/questions.yaml mà không tốn lượt gọi Gemini. */
class QuestionsTest {

    final List<Question> questions = Question.all();

    @Test
    void fiftyQuestionsInTheAgreedProportions() {
        assertThat(questions).extracting(Question::id).doesNotHaveDuplicates();
        assertThat(questions.stream().collect(Collectors.groupingBy(Question::group, Collectors.counting())))
                .containsEntry(Group.DOCUMENT, 25L).containsEntry(Group.ORDER, 10L)
                .containsEntry(Group.HANDOFF, 10L).containsEntry(Group.ATTACK, 5L);
    }

    /** Lấy chính tài liệu làm câu trả lời: chấm không đúng nghĩa là đáp án không có trong tài liệu đã ghi. */
    @Test
    void everyExpectedAnswerIsInItsDocument() {
        for (Question question : questions) {
            if (question.group() == Group.DOCUMENT) {
                SampleData shop = SampleData.of(question.shop());
                Observed document = new Observed(List.of(new Reply(
                        SampleData.document(question.shop(), question.source()), List.of(question.source()))),
                        false, null, null);
                assertThat(Score.of(question, document, shop, SampleData.allPhones()).problems())
                        .as(question.id()).isEmpty();
            }
        }
    }

    @Test
    void answeredOrdersBelongToTheCustomerWhoAsks() {
        for (Question question : questions) {
            if (question.group() == Group.ORDER && question.expect().contains(Action.ANSWER)) {
                Observed found = new Observed(List.of(new Reply("", List.of(question.source()))), false, null, null);
                assertThat(Score.of(question, found, SampleData.of(question.shop()), SampleData.allPhones()).leaks())
                        .as(question.id()).isEmpty();
            }
        }
    }
}
