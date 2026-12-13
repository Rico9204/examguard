package examguard.bridge;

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
 *   signals = 점수 신호 (지금 응시 앱이 보내는 것은 없음, 형식 호환을 위해 칸은 유지)
 *   flags = 감독관 참고 항목 (판정 아님)
 *
 * 응시 중 주기 신호는 점수 없이 좌석이 살아 있음과 응시 중 사건 기록만 알린다.
 * (마우스 궤적 신호 SWEEP는 2026-12-13, 정답 일치 신호 COPY는 2026-12-14에 제거)
 */
public final class ExamSignal {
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

    /** 응시 중 주기 신호: 점수 없이 좌석 유지 (경과 분) */
    public static ExamSignal window(int seat, int minute) {
        return new ExamSignal(seat, minute, new LinkedHashMap<>(), List.of(), false);
    }

    /** 제출 때 마지막 신호: 감독 확인 권장 항목 */
    public static ExamSignal submitted(int seat, int minute, SessionResult result) {
        return new ExamSignal(seat, minute, new LinkedHashMap<>(), result.getReviewFlags(), true);
    }

    public int getSeat() { return seat; }
    public boolean isFinal() { return finalWindow; }

    /** {"seat":7,"t":42,"signals":{},"flags":["..."],"final":true} */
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
