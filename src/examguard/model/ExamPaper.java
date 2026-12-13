package examguard.model;

import examguard.fingerprint.NumberMark;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 한 학생에게 배부되는 개인화 시험지. 베끼기 탐지에 쓰는 숫자 표시도 함께 가진다. */
public class ExamPaper {
    public static final String[] CIRCLED = {"①", "②", "③", "④", "⑤", "⑥"};

    private final Student student;
    private final List<QuestionVariant> variants;
    private final List<NumberMark> numberMarks;

    public ExamPaper(Student student, List<QuestionVariant> variants, List<NumberMark> numberMarks) {
        this.student = student;
        this.variants = Collections.unmodifiableList(new ArrayList<>(variants));
        this.numberMarks = Collections.unmodifiableList(new ArrayList<>(numberMarks));
    }

    public Student getStudent() { return student; }
    public List<QuestionVariant> getVariants() { return variants; }
    public List<NumberMark> getNumberMarks() { return numberMarks; }

    /** answers: 문항 번호(0부터) → 학생이 적은 답 */
    public int grade(Map<Integer, String> answers) {
        int score = 0;
        for (int i = 0; i < variants.size(); i++) {
            QuestionVariant v = variants.get(i);
            if (v.isCorrect(answers.get(i))) {
                score += v.getSource().getPoints();
            }
        }
        return score;
    }

    public int getMaxScore() {
        int sum = 0;
        for (QuestionVariant v : variants) sum += v.getSource().getPoints();
        return sum;
    }

    public String answerLabel(int index) {
        QuestionVariant v = variants.get(index);
        if (!v.isMultipleChoice()) return v.getCorrectAnswer();
        int k = Integer.parseInt(v.getCorrectAnswer()) - 1;
        return CIRCLED[k] + " " + v.getChoices().get(k);
    }
}
