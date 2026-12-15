package examguard.model;

import java.util.Random;

/** 문제 은행에 들어가는 원본 문항. */
public abstract class Question {
    private final String id;
    private final String template;
    private final int points;
    private String category = "";
    private int expectedSeconds = 60;

    protected Question(String id, String template, int points) {
        this.id = id;
        this.template = template;
        this.points = points;
    }

    public String getId() { return id; }
    /** 문제 문장 */
    public String getTemplate() { return template; }
    public int getPoints() { return points; }

    /** 과목·출제 유형 표시 (예: "정보처리산업기사 유형 · 운영체제"). 없으면 빈 문자열 */
    public String getCategory() { return category; }

    /** 문제 은행에 넣을 때 이어서 쓸 수 있도록 자기 자신을 돌려준다. */
    public Question withCategory(String category) {
        this.category = category == null ? "" : category;
        return this;
    }

    /** 보통 수험자가 푸는 데 걸리는 시간(초). "너무 빨리 맞힌 문제"를 찾는 기준이 된다. */
    public int getExpectedSeconds() { return expectedSeconds; }

    public Question withExpectedSeconds(int seconds) {
        this.expectedSeconds = seconds;
        return this;
    }

    /** 학생별 변형본을 만든다 (보기 순서는 응시자와 무관하게 문항마다 고정). */
    public abstract QuestionVariant createVariant(Random random);

    public abstract String getTypeName();
}
