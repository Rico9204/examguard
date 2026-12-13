package examguard.model;

import java.util.Collections;
import java.util.Random;

/** 숫자 단답형 문항: 정해진 정수 정답 하나. */
public class NumericQuestion extends Question {
    private final int answer;

    public NumericQuestion(String id, String template, int points, int answer) {
        super(id, template, points);
        this.answer = answer;
    }

    @Override
    public QuestionVariant createVariant(Random random) {
        return new QuestionVariant(this, getTemplate(), Collections.<String>emptyList(), String.valueOf(answer));
    }

    @Override
    public String getTypeName() {
        return "단답형(숫자)";
    }
}
