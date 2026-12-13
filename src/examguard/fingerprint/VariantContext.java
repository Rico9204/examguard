package examguard.fingerprint;

import examguard.model.Student;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** 시험지 한 부를 만드는 동안 각 표시 층(FingerprintLayer)이 공유하는 상태. */
public class VariantContext {
    private final Student student;
    private final Random random;
    private int questionIndex;
    private final Map<String, Integer> variables = new HashMap<>();
    private final List<NumberMark> numberMarks = new ArrayList<>();

    public VariantContext(Student student, Random random) {
        this.student = student;
        this.random = random;
    }

    public void beginQuestion(int index) {
        questionIndex = index;
        variables.clear();
    }

    /** 현재 상태를 기억한다 (문항 조건에 맞지 않아 숫자를 다시 뽑을 때 되돌리기 위해) */
    public int[] mark() {
        return new int[]{numberMarks.size()};
    }

    public void rollback(int[] mark) {
        while (numberMarks.size() > mark[0]) numberMarks.remove(numberMarks.size() - 1);
        variables.clear();
    }

    public void putVariable(String name, int value, boolean traceable) {
        variables.put(name, value);
        if (traceable) {
            numberMarks.add(new NumberMark(questionIndex, name, value));
        }
    }

    public Student getStudent() { return student; }
    public Random getRandom() { return random; }
    public int getQuestionIndex() { return questionIndex; }
    public Map<String, Integer> getVariables() { return Collections.unmodifiableMap(variables); }
    public List<NumberMark> getNumberMarks() { return new ArrayList<>(numberMarks); }
}
