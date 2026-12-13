package examguard.fingerprint;

import examguard.model.ExamPaper;
import examguard.model.Question;
import examguard.model.QuestionBank;
import examguard.model.QuestionVariant;
import examguard.model.Student;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 문제 은행 + 비밀키 + 학생 → 학생별 개인화 시험지.
 * 같은 학생이면 언제 만들어도 같은 시험지가 나온다(시드가 학번과 비밀키로 정해짐).
 * 숫자만 학생마다 바꿔 옆 사람과 정답이 달라지게 한다(베끼기 탐지의 근거).
 * 유출 추적은 화면 전체에 찍는 워터마크(응시번호)가 맡는다.
 */
public class ExamGenerator {
    private static final int MAX_RETRIES = 200;

    private final QuestionBank bank;
    private final String secretKey;
    private final List<FingerprintLayer> layers;
    /** 영역(category)별로 출제할 문항 수. 0이면 은행의 모든 문제를 낸다. */
    private int perCategory = 0;

    public ExamGenerator(QuestionBank bank, String secretKey, List<FingerprintLayer> layers) {
        this.bank = bank;
        this.secretKey = secretKey;
        this.layers = Collections.unmodifiableList(new ArrayList<>(layers));
    }

    public static ExamGenerator createDefault(QuestionBank bank, String secretKey) {
        return new ExamGenerator(bank, secretKey, Arrays.<FingerprintLayer>asList(new NumericLayer()));
    }

    /**
     * 영역별 균등 추출: 과목/영역(category)마다 n문항씩만 출제한다 (0이면 전부).
     * 난이도는 영역·배점으로 맞추므로, 등급별 추출이 아니라 영역별 균등 추출을 쓴다.
     */
    public ExamGenerator withQuestionsPerCategory(int n) {
        this.perCategory = Math.max(0, n);
        return this;
    }

    public int getQuestionsPerCategory() {
        return perCategory;
    }

    /**
     * 이번 시험에 낼 문항 목록. perCategory가 0이면 은행 전체, 아니면 영역마다 perCategory개씩 고른다.
     * 어느 문항을 고를지는 비밀키로만 정해지므로(학생과 무관) 모든 학생이 같은 문항을 받아 난이도가 같고,
     * 숫자 개인화는 그 위에 따로 적용된다.
     */
    public List<Question> selectedQuestions() {
        if (perCategory <= 0) {
            return bank.getQuestions();
        }
        Map<String, List<Question>> byCategory = new LinkedHashMap<>();
        for (Question q : bank.getQuestions()) {
            byCategory.computeIfAbsent(q.getCategory(), k -> new ArrayList<>()).add(q);
        }
        List<Question> selected = new ArrayList<>();
        for (Map.Entry<String, List<Question>> e : byCategory.entrySet()) {
            List<Question> pool = new ArrayList<>(e.getValue());
            Collections.shuffle(pool, new Random(hash("select", e.getKey())));
            selected.addAll(pool.subList(0, Math.min(perCategory, pool.size())));
        }
        return selected;
    }

    public ExamPaper generate(Student student) {
        VariantContext ctx = new VariantContext(student, new Random(seedFor(student)));
        List<QuestionVariant> variants = new ArrayList<>();
        List<Question> questions = selectedQuestions();
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            ctx.beginQuestion(i);
            String text = q.getTemplate();
            // 난이도 조건(withConstraint)에 맞는 숫자가 나올 때까지 다시 뽑는다.
            for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
                int[] mark = ctx.mark();
                text = q.getTemplate();
                for (FingerprintLayer layer : layers) {
                    text = layer.apply(text, ctx);
                }
                if (q.accepts(ctx.getVariables())) break;
                if (attempt == MAX_RETRIES - 1) {
                    throw new IllegalStateException(q.getId() + ": 조건을 만족하는 숫자를 찾지 못했습니다");
                }
                ctx.rollback(mark);
            }
            variants.add(q.createVariant(text, ctx));
        }
        return new ExamPaper(student, variants, ctx.getNumberMarks());
    }

    private long seedFor(Student student) {
        return hash("variant", student.getStudentNo());
    }

    private long hash(String purpose, String subject) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest((purpose + ":" + secretKey + ":" + subject)
                    .getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(h).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 문제 은행 점검: 빈 템플릿이나 치환되지 않고 남은 [[...]] 표시를 경고한다. */
    public List<String> validate() {
        List<String> warnings = new ArrayList<>();
        for (Question q : bank.getQuestions()) {
            String t = q.getTemplate();
            if (t == null || t.trim().isEmpty()) {
                warnings.add(q.getId() + ": 빈 문제 템플릿");
            } else if (t.contains("[[")) {
                warnings.add(q.getId() + ": 처리되지 않은 [[...]] 표시가 남아 있습니다");
            }
        }
        // 영역별 균등 추출: 문항이 모자란 영역, 영역 안 배점이 달라 학생 간 총점이 흔들릴 수 있는 경우
        if (perCategory > 0) {
            Map<String, List<Question>> byCategory = new LinkedHashMap<>();
            for (Question q : bank.getQuestions()) byCategory.computeIfAbsent(q.getCategory(), k -> new ArrayList<>()).add(q);
            for (Map.Entry<String, List<Question>> e : byCategory.entrySet()) {
                if (e.getValue().size() < perCategory) {
                    warnings.add("영역 '" + e.getKey() + "': 문항이 " + e.getValue().size() + "개뿐이라 " + perCategory + "개를 다 낼 수 없습니다");
                }
                if (e.getValue().stream().mapToInt(Question::getPoints).distinct().count() > 1) {
                    warnings.add("영역 '" + e.getKey() + "': 문항 배점이 서로 달라 어떤 문항이 뽑히느냐에 따라 총점이 달라집니다");
                }
            }
        }
        int total = selectedQuestions().stream().mapToInt(Question::getPoints).sum();
        int max = bank.getMaxScore();
        if (total != max) warnings.add("출제 문항 배점 합계가 " + total + "점입니다 (만점 " + max + "점과 다름)");
        return warnings;
    }

    public QuestionBank getBank() { return bank; }
    public List<FingerprintLayer> getLayers() { return layers; }
}
