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
 * 이번 시험 문항은 영역(과목)마다 비밀키로 뽑아 모든 응시자가 같다(난이도 동일).
 * 응시자마다 다른 것은 영역 안 문항 순서뿐이다(객관식 보기 순서는 모두 같음).
 * 같은 학생이면 언제 만들어도 같은 시험지가 나온다(시드가 학번과 비밀키로 정해짐).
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

    /** 이 학생이 받을 문항: 이번 시험 문항(모두 같음)을 영역 안에서 학생마다 다른 순서로. */
    public List<Question> questionsFor(Student student) {
        return ordered(new Random(seedFor(student)));
    }

    public ExamPaper generate(Student student) {
        Random random = new Random(seedFor(student));
        List<QuestionVariant> variants = new ArrayList<>();
        for (Question q : ordered(random)) variants.add(q.createVariant(random));
        return new ExamPaper(student, variants);
    }

    /**
     * 이번 시험에 낼 문항 (영역 순서 그대로). 어느 문항을 낼지는 비밀키로만 정하므로 모든 학생이 같은 문항을 받아
     * 난이도가 같다. 시험마다 비밀키를 바꾸면 다른 문항이 뽑힌다.
     */
    public Map<String, List<Question>> selectedByCategory() {
        Map<String, List<Question>> selected = new LinkedHashMap<>();
        for (Map.Entry<String, List<Question>> e : byCategory().entrySet()) {
            List<Question> pool = new ArrayList<>(e.getValue());
            if (perCategory > 0) {
                Collections.shuffle(pool, new Random(hash("select:" + secretKey + ":" + e.getKey())));
                pool = new ArrayList<>(pool.subList(0, Math.min(perCategory, pool.size())));
                pool.sort(java.util.Comparator.comparingInt(e.getValue()::indexOf)); // 뽑힌 문항은 은행 순서로
            }
            selected.put(e.getKey(), pool);
        }
        return selected;
    }

    /** 이번 시험 문항 전체 (모든 학생 같음, 은행 순서) */
    public List<Question> selectedQuestions() {
        List<Question> all = new ArrayList<>();
        selectedByCategory().values().forEach(all::addAll);
        return all;
    }

    /** 영역 순서는 그대로 두고, 영역 안 문항 순서만 학생마다 섞는다. */
    private List<Question> ordered(Random random) {
        List<Question> out = new ArrayList<>();
        for (List<Question> qs : selectedByCategory().values()) {
            List<Question> shuffled = new ArrayList<>(qs);
            Collections.shuffle(shuffled, random);
            out.addAll(shuffled);
        }
        return out;
    }

    private Map<String, List<Question>> byCategory() {
        Map<String, List<Question>> m = new LinkedHashMap<>();
        for (Question q : bank.getQuestions()) m.computeIfAbsent(q.getCategory(), k -> new ArrayList<>()).add(q);
        return m;
    }

    private long seedFor(Student student) {
        return hash("variant:" + secretKey + ":" + student.getStudentNo());
    }

    private static long hash(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(s.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(h).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 문제 은행 점검: 빈 문제, 영역별 문항 수, 배점 합계를 경고한다. */
    public List<String> validate() {
        List<String> warnings = new ArrayList<>();
        for (Question q : bank.getQuestions()) {
            String t = q.getTemplate();
            if (t == null || t.trim().isEmpty()) {
                warnings.add(q.getId() + ": 빈 문제");
            }
        }
        if (perCategory > 0) {
            for (Map.Entry<String, List<Question>> e : byCategory().entrySet()) {
                if (e.getValue().size() < perCategory) {
                    warnings.add("영역 '" + e.getKey() + "': 문항이 " + e.getValue().size() + "개뿐이라 " + perCategory + "개를 다 낼 수 없습니다");
                }
            }
        }
        int total = selectedQuestions().stream().mapToInt(Question::getPoints).sum();
        int max = bank.getMaxScore();
        if (total != max) warnings.add("출제 문항 배점 합계가 " + total + "점입니다 (만점 " + max + "점과 다름)");
        return warnings;
    }

    public QuestionBank getBank() { return bank; }
}
