package examguard.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 문제 은행. 실제 과제에서는 관리자 화면에서 등록·수정하고 파일로 저장하도록 확장한다. */
public class QuestionBank {
    private final List<Question> questions = new ArrayList<>();

    public void add(Question q) {
        questions.add(q);
    }

    public List<Question> getQuestions() {
        return Collections.unmodifiableList(questions);
    }

    public int size() {
        return questions.size();
    }

    /**
     * 시연용 문제 6개 (합계 100점). {{x:lo-hi}}는 학생마다 다른 숫자가 들어가는 자리다.
     * 실제 과제에서는 과목/영역(category)별로 문제를 여러 개 넣고 영역별 균등 추출로 출제한다.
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
