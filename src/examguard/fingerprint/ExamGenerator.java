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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 문제 은행 + 비밀키 + 학생 → 학생별 시험지.
 * 영역(과목)마다 은행에서 응시자별로 다른 문항을 뽑고, 문항 순서와 보기 순서도 응시자마다 섞는다.
 * 같은 학생이면 언제 만들어도 같은 시험지가 나온다(시드가 학번과 비밀키로 정해짐).
 * 영역마다 같은 수를 뽑고 영역 안 배점이 같으면 만점과 과목 구성은 모두에게 같다.
 * 유출 추적은 화면 전체에 찍는 워터마크(응시번호)가 맡는다.
 */
public class ExamGenerator {
    private final QuestionBank bank;
    private final String secretKey;
    /** 영역(category)별로 출제할 문항 수. 0이면 은행의 모든 문제를 낸다(순서만 섞음). */
    private int perCategory = 0;

    public ExamGenerator(QuestionBank bank, String secretKey) {
        this.bank = bank;
        this.secretKey = secretKey;
    }

    public static ExamGenerator createDefault(QuestionBank bank, String secretKey) {
        return new ExamGenerator(bank, secretKey);
    }

    /** 영역별 균등 추출: 과목/영역(category)마다 n문항씩만 출제한다 (0이면 전부). */
    public ExamGenerator withQuestionsPerCategory(int n) {
        this.perCategory = Math.max(0, n);
        return this;
    }

    public int getQuestionsPerCategory() {
        return perCategory;
    }

    /** 이 학생이 받을 문항 (영역 순서는 은행 그대로, 영역 안에서 학생마다 다른 문항·순서). */
    public List<Question> questionsFor(Student student) {
        return pick(new Random(seedFor(student)));
    }

    public ExamPaper generate(Student student) {
        Random random = new Random(seedFor(student));
        List<QuestionVariant> variants = new ArrayList<>();
        for (Question q : pick(random)) variants.add(q.createVariant(random));
        return new ExamPaper(student, variants);
    }

    private List<Question> pick(Random random) {
        List<Question> selected = new ArrayList<>();
        for (List<Question> pool : byCategory().values()) {
            List<Question> shuffled = new ArrayList<>(pool);
            Collections.shuffle(shuffled, random);
            selected.addAll(perCategory <= 0 ? shuffled : shuffled.subList(0, Math.min(perCategory, shuffled.size())));
        }
        return selected;
    }

    private Map<String, List<Question>> byCategory() {
        Map<String, List<Question>> m = new LinkedHashMap<>();
        for (Question q : bank.getQuestions()) m.computeIfAbsent(q.getCategory(), k -> new ArrayList<>()).add(q);
        return m;
    }

    private long seedFor(Student student) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(("variant:" + secretKey + ":" + student.getStudentNo()).getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(h).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 문제 은행 점검: 빈 문제, 영역별 문항 수·배점 문제를 경고한다. */
    public List<String> validate() {
        List<String> warnings = new ArrayList<>();
        for (Question q : bank.getQuestions()) {
            String t = q.getTemplate();
            if (t == null || t.trim().isEmpty()) {
                warnings.add(q.getId() + ": 빈 문제");
            }
        }
        // 응시자마다 다른 문항을 뽑으므로, 영역 안 배점이 다르면 응시자 간 만점이 달라진다
        int total = 0;
        for (Map.Entry<String, List<Question>> e : byCategory().entrySet()) {
            List<Question> pool = e.getValue();
            int n = perCategory <= 0 ? pool.size() : Math.min(perCategory, pool.size());
            if (perCategory > 0 && pool.size() < perCategory) {
                warnings.add("영역 '" + e.getKey() + "': 문항이 " + pool.size() + "개뿐이라 " + perCategory + "개를 다 낼 수 없습니다");
            }
            if (perCategory > 0 && pool.size() > perCategory
                    && pool.stream().mapToInt(Question::getPoints).distinct().count() > 1) {
                warnings.add("영역 '" + e.getKey() + "': 문항 배점이 서로 달라 응시자마다 만점이 달라집니다");
            }
            total += n == pool.size() ? pool.stream().mapToInt(Question::getPoints).sum() : n * pool.get(0).getPoints();
        }
        int max = bank.getMaxScore();
        if (total != max) warnings.add("출제 문항 배점 합계가 " + total + "점입니다 (만점 " + max + "점과 다름)");
        return warnings;
    }

    public QuestionBank getBank() { return bank; }
}
