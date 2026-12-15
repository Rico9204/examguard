package examguard.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 객관식 문항: 보기 순서는 모든 응시자가 같다.
 * 문제 파일에는 정답·오답만 적혀 있으므로, 정답이 늘 1번이 되지 않게 문항 ID로 정한 순서로 한 번 섞어 모두에게 같이 쓴다.
 */
public class MultipleChoiceQuestion extends Question {
    private final String correct;
    private final List<String> distractors;

    public MultipleChoiceQuestion(String id, String template, int points, String correct, String... distractors) {
        super(id, template, points);
        this.correct = correct;
        this.distractors = Arrays.asList(distractors);
    }

    @Override
    public QuestionVariant createVariant(Random random) {
        List<String> choices = new ArrayList<>();
        choices.add(correct);
        choices.addAll(distractors);
        Collections.shuffle(choices, new Random(choiceSeed())); // 응시자와 무관, 문항마다 고정
        String answer = String.valueOf(choices.indexOf(correct) + 1); // "1" ~ "4"
        return new QuestionVariant(this, getTemplate(), choices, answer);
    }

    /**
     * 문항 ID로 정하는 보기 순서 시드. ID가 비슷하면(S3-01, S3-02 …) java.util.Random의 첫 난수도 비슷해
     * 정답 번호가 한쪽으로 몰리므로, ID를 해시(MD5)해 시드를 고르게 퍼뜨린다.
     */
    private long choiceSeed() {
        return java.util.UUID.nameUUIDFromBytes(("choices:" + getId()).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .getMostSignificantBits();
    }

    @Override
    public String getTypeName() {
        return "객관식";
    }
}
