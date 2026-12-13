package examguard.data;

import examguard.analysis.Sample;
import examguard.analysis.SuspicionReport;
import examguard.model.ExamPaper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 제출된 응시 한 번의 결과 (불변). 채점·분석이 끝난 뒤 저장소와 대시보드에 함께 넘긴다. */
public class SessionResult {
    private final ExamPaper paper;
    private final Map<Integer, String> answers;
    private final int score;
    private final List<Sample> samples;
    private final SuspicionReport report;
    private final List<String> foreignAnswers;
    private final List<String> reviewFlags;
    private final long[] timeSpentMs;
    private final boolean keyboardMode;
    private final long startedAt;
    private final long submittedAt;

    public SessionResult(ExamPaper paper, Map<Integer, String> answers, int score, List<Sample> samples,
                         SuspicionReport report, List<String> foreignAnswers, List<String> reviewFlags,
                         long[] timeSpentMs, boolean keyboardMode, long startedAt, long submittedAt) {
        this.paper = paper;
        this.answers = Collections.unmodifiableMap(new HashMap<>(answers));
        this.score = score;
        this.samples = Collections.unmodifiableList(new ArrayList<>(samples));
        this.report = report;
        this.foreignAnswers = Collections.unmodifiableList(new ArrayList<>(foreignAnswers));
        this.reviewFlags = Collections.unmodifiableList(new ArrayList<>(reviewFlags));
        this.timeSpentMs = timeSpentMs.clone();
        this.keyboardMode = keyboardMode;
        this.startedAt = startedAt;
        this.submittedAt = submittedAt;
    }

    public ExamPaper getPaper() { return paper; }
    /** 문항 번호(0부터) → 적은 답 */
    public Map<Integer, String> getAnswers() { return answers; }
    public int getScore() { return score; }
    public List<Sample> getSamples() { return samples; }
    public SuspicionReport getReport() { return report; }
    /** 다른 학생 시험지의 정답과 일치한 답 (답 공유 의심) */
    public List<String> getForeignAnswers() { return foreignAnswers; }
    /** 감독관 확인 권장 항목 (판정 아님) */
    public List<String> getReviewFlags() { return reviewFlags; }
    public long[] getTimeSpentMs() { return timeSpentMs.clone(); }
    public boolean isKeyboardMode() { return keyboardMode; }
    public long getStartedAt() { return startedAt; }
    public long getSubmittedAt() { return submittedAt; }
}
