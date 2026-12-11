package examguard.bridge;

import examguard.analysis.SuspicionReport;
import examguard.analysis.SuspicionScorer;
import examguard.data.SessionResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 감독 서버로 보내는 신호 한 건 (불변). 새로 계산하지 않고 이미 있는 결과의 형식만 바꾼다.
 *
 *   SWEEP = 궤적 의심 점수에서 정상 범위(40점 미만)를 뺀 세기 0~1  (SuspicionReport, 표본이 충분할 때만)
 *   COPY  = 다른 학생 정답과 2문항 이상 일치하면 1, 아니면 0  (AnswerCheck, 제출 때만)
 *   flags = 감독관 참고 항목 (판정 아님)
 *
 * 신호 이름(SWEEP/COPY)은 팀 합의 전 가정값이다. 바뀌면 이 클래스의 상수만 고치면 된다.
 */
public final class ExamSignal {
    public static final String SWEEP = "SWEEP";
    public static final String COPY = "COPY";

    private final int seat;
    private final int minute;
    private final Map<String, Double> signals;
    private final List<String> flags;
    private final boolean finalWindow;

    public ExamSignal(int seat, int minute, Map<String, Double> signals, List<String> flags, boolean finalWindow) {
        this.seat = seat;
        this.minute = minute;
        this.signals = Collections.unmodifiableMap(new LinkedHashMap<>(signals));
        this.flags = Collections.unmodifiableList(new ArrayList<>(flags));
        this.finalWindow = finalWindow;
    }

    /** 응시 중 주기 신호: 지금까지의 궤적 점수와 응시 중 사건 기록 */
    public static ExamSignal window(int seat, int minute, SuspicionReport report, List<String> notes) {
        Map<String, Double> s = new LinkedHashMap<>();
        putSweep(s, report);
        return new ExamSignal(seat, minute, s, notes, false);
    }

    /** 제출 때 마지막 신호: 최종 궤적 점수 + 베끼기 정황 + 감독 확인 권장 항목 */
    public static ExamSignal submitted(int seat, int minute, SessionResult result) {
        Map<String, Double> s = new LinkedHashMap<>();
        putSweep(s, result.getReport());
        s.put(COPY, result.getForeignAnswers().isEmpty() ? 0.0 : 1.0);
        return new ExamSignal(seat, minute, s, result.getReviewFlags(), true);
    }

    /** 표본이 부족하면 점수가 의미 없으므로 아예 보내지 않는다 (0으로 보내면 "정상"으로 오해됨) */
    private static void putSweep(Map<String, Double> s, SuspicionReport report) {
        if (report != null && report.isSufficient()) s.put(SWEEP, sweepStrength(report.getTotal()));
    }

    /**
     * 궤적 점수(0~100) → 증거 세기 x∈[0,1]. 정상 범위(주의 기준 미만)는 0, 그 위를 0~1로 편다.
     * 점수/100을 그대로 쓰면 정상 읽기(8~15점)도 감독 서버의 SWEEP 손익분기(x≈0.11)를 넘어
     * 성실한 응시자가 매분 조금씩 의심 쪽으로 쌓였다. 변환 후 손익분기는 약 47점(주의 구간 아래쪽).
     */
    public static double sweepStrength(int total) {
        int t = Math.max(0, Math.min(100, total));
        return Math.max(0, t - SuspicionScorer.CAUTION) / (double) (100 - SuspicionScorer.CAUTION);
    }

    public int getSeat() { return seat; }
    public int getMinute() { return minute; }
    public Map<String, Double> getSignals() { return signals; }
    public List<String> getFlags() { return flags; }
    public boolean isFinal() { return finalWindow; }

    /** {"seat":7,"t":42,"signals":{"SWEEP":0.81},"flags":["..."],"final":false} */
    public String toJson() {
        StringBuilder b = new StringBuilder();
        b.append("{\"seat\":").append(seat).append(",\"t\":").append(minute).append(",\"signals\":{");
        int i = 0;
        for (Map.Entry<String, Double> e : signals.entrySet()) {
            if (i++ > 0) b.append(',');
            quote(b, e.getKey()).append(':').append(String.format(Locale.ROOT, "%.3f", e.getValue()));
        }
        b.append("},\"flags\":[");
        for (int j = 0; j < flags.size(); j++) {
            if (j > 0) b.append(',');
            quote(b, flags.get(j));
        }
        return b.append("],\"final\":").append(finalWindow).append('}').toString();
    }

    private static StringBuilder quote(StringBuilder b, String s) {
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"');
    }

    @Override
    public String toString() {
        return toJson();
    }
}
