package examguard.model;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 문제 은행. 문항은 questions/ 폴더의 문제 파일에서 읽는다({@link #loadDefault}, 형식은 {@link QuestionFile}).
 * 폴더가 없거나 파일에 틀린 곳이 있으면 코드에 들어 있는 시연용 문제({@link #createSample})로 실행한다.
 */
public class QuestionBank {
    /** 문제 파일 폴더 이름 (examguard 프로젝트 폴더 아래) */
    public static final String FOLDER = "questions";

    private final List<Question> questions = new ArrayList<>();
    private int questionsPerCategory;
    /** 시험 시간(분). 문제 파일 [설정]의 "시험 시간", 없으면 15분(시연용) */
    private int examMinutes = 15;
    /** 만점 = 출제 문항 배점 합계의 기대값. 문제 파일 [설정]의 "만점", 없으면 100 */
    private int maxScore = 100;

    public int getExamMinutes() { return examMinutes; }

    public int getMaxScore() { return maxScore; }

    public void add(Question q) {
        questions.add(q);
    }

    /** 영역별 출제 문항 수 (0 = 전부). 문제 파일의 [설정]에서 정한다. */
    public int getQuestionsPerCategory() {
        return questionsPerCategory;
    }

    public QuestionBank withQuestionsPerCategory(int n) {
        this.questionsPerCategory = Math.max(0, n);
        return this;
    }

    /** 읽은 결과: 문제 은행 + 사람에게 보여 줄 안내(어디서 읽었는지, 오류) */
    public static final class Loaded {
        public final QuestionBank bank;
        /** 문제 파일 오류 (비어 있으면 정상) */
        public final List<String> errors;
        public final String source;

        Loaded(QuestionBank bank, List<String> errors, String source) {
            this.bank = bank;
            this.errors = errors;
            this.source = source;
        }
    }

    /**
     * questions/ 폴더의 *.txt(이름이 _로 시작하는 파일 제외, 이름순)를 읽는다.
     * 작업 폴더 → 그 아래 examguard 폴더 순으로 찾는다(VS Code에서 상위 폴더를 열고 실행해도 되도록).
     * 폴더·문항이 없거나 오류가 있으면 시연용 문제로 대신하고, 오류는 errors로 돌려준다.
     */
    public static Loaded loadDefault() {
        Path cwd = Paths.get("").toAbsolutePath();
        for (Path dir : new Path[]{cwd.resolve(FOLDER), cwd.resolve("examguard").resolve(FOLDER)}) {
            if (Files.isDirectory(dir)) return load(dir);
        }
        return new Loaded(createSample(), Collections.<String>emptyList(), "코드에 들어 있는 시연용 문제 (" + FOLDER + " 폴더 없음)");
    }

    public static Loaded load(Path dir) {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.txt")) {
            for (Path p : ds) if (!p.getFileName().toString().startsWith("_")) files.add(p);
        } catch (IOException e) {
            return new Loaded(createSample(), Collections.singletonList(dir + " 폴더를 읽지 못했습니다: " + e.getMessage()),
                    "코드에 들어 있는 시연용 문제");
        }
        Collections.sort(files);
        try {
            QuestionFile.Result r = QuestionFile.read(files);
            if (r.questions.isEmpty()) {
                return new Loaded(createSample(), Collections.<String>emptyList(), "코드에 들어 있는 시연용 문제 (" + dir + "에 문항 없음)");
            }
            QuestionBank bank = new QuestionBank();
            r.questions.forEach(bank::add);
            bank.withQuestionsPerCategory(Math.max(0, r.questionsPerCategory));
            if (r.examMinutes > 0) bank.examMinutes = r.examMinutes;
            if (r.maxScore > 0) bank.maxScore = r.maxScore;
            return new Loaded(bank, Collections.<String>emptyList(), dir + " (" + files.size() + "개 파일, " + bank.size() + "문항)");
        } catch (QuestionFile.Errors e) {
            return new Loaded(createSample(), e.getMessages(), "코드에 들어 있는 시연용 문제 (문제 파일 오류)");
        } catch (IOException e) {
            return new Loaded(createSample(), Collections.singletonList("문제 파일을 읽지 못했습니다: " + e.getMessage()),
                    "코드에 들어 있는 시연용 문제");
        }
    }

    public List<Question> getQuestions() {
        return Collections.unmodifiableList(questions);
    }

    public int size() {
        return questions.size();
    }

    /**
     * 시연용 문제 6개 (합계 100점). {{x:lo-hi}}는 학생마다 다른 숫자가 들어가는 자리다.
     * questions/기본문제.txt와 같은 내용이다(SelfTest 8번이 학생 40명 시험지가 똑같은지 확인).
     * 문제 파일을 못 읽을 때의 대체용이며, 문제 추가는 파일에서 한다.
     */
    public static QuestionBank createSample() {
        QuestionBank bank = new QuestionBank();

        bank.add(new NumericQuestion("Q1",
                "한 반 학생 {{a:21-39}}명이 {{b:4-9}}명씩 조를 이룰 때, "
                + "조에 들어가지 못하는 학생 수를 구하시오.",
                15, v -> v.get("a") % v.get("b"))
                .withConstraint(v -> v.get("a") % v.get("b") != 0) // 나머지 0은 더 쉬우므로 제외
                .withExpectedSeconds(60)
                .withCategory("수리"));

        bank.add(new NumericQuestion("Q2",
                "정가 {{p:12-48}},000원인 운동화를 {{d:15-35}}% 할인받아 샀다. "
                + "실제로 지불한 금액은 몇 원인지 답하시오.",
                20, v -> v.get("p") * 10 * (100 - v.get("d")))
                .withConstraint(v -> v.get("d") % 5 == 0) // 17%처럼 암산이 어려운 할인율 제외
                .withExpectedSeconds(90)
                .withCategory("수리"));

        bank.add(new MultipleChoiceQuestion("Q3",
                "다음 중 자바에서 한 클래스가 여러 타입의 역할을 "
                + "동시에 갖도록 할 때 쓰는 것을 고르시오.",
                15, "interface", "static", "final", "transient")
                .withExpectedSeconds(30)
                .withCategory("자바"));

        bank.add(new MultipleChoiceQuestion("Q4",
                "부모 클래스의 메서드를 자식 클래스에서 "
                + "다시 정의하는 것을 무엇이라 하는가?",
                15, "오버라이딩", "오버로딩", "캡슐화", "직렬화")
                .withExpectedSeconds(30)
                .withCategory("자바"));

        bank.add(new NumericQuestion("Q5",
                "int[] arr = new int[{{n:12-30}}]; 일 때, "
                + "마지막 원소의 인덱스는 얼마인가?",
                15, v -> v.get("n") - 1)
                .withExpectedSeconds(40)
                .withCategory("자바"));

        // 정보처리산업기사 필기 운영체제 단원에서 자주 나오는 개념(HRN 스케줄링)을
        // 같은 형식으로 새로 쓴 문제. 실제 기출 문장을 옮긴 것이 아니다.
        bank.add(new MultipleChoiceQuestion("Q6",
                "HRN 스케줄링 방식에서 "
                + "작업의 우선순위를 구하는 식으로 옳은 것은?",
                20,
                "(대기 시간 + 서비스 시간) / 서비스 시간",
                "(대기 시간 + 서비스 시간) / 대기 시간",
                "서비스 시간 / (대기 시간 + 서비스 시간)",
                "(대기 시간 - 서비스 시간) / 서비스 시간")
                .withCategory("운영체제")
                .withExpectedSeconds(40));

        return bank;
    }
}
