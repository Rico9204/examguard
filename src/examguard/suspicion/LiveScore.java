package examguard.suspicion;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 웹캠 시연의 실시간 점수(응시자 1명). 우도비 공식과 p1·p0는 {@link ScoreEngine}·{@link SignalType}을 쓰되 시연용으로 다르게 한 점:
 * 신호별 점수는 0 아래로 내려가지 않고, 웹캠 행동이 반복되면 가중치를 곱하며, 상한이 더 높다.
 * 합성 실험(E1~E5)은 이 클래스를 쓰지 않는다. 모든 값은 실측 전 가정값이다.
 */
public final class LiveScore {
    public enum Signal {
        GAZE("고개 이탈(시선)", SignalType.GAZE.p1, SignalType.GAZE.p0, 4, true, "ScoreEngine.GAZE 값"),
        TOUCH("손-얼굴 접촉", SignalType.TEMPLE.p1, SignalType.TEMPLE.p0, 7, true, "ScoreEngine.TEMPLE 값, 상한 상향"),
        SEAT("자리 이탈(얼굴·어깨 없음)", 0.15, 0.02, 6, true, "가정값(미검증)"),
        MULTI("얼굴 2개 이상 감지", 0.08, 0.003, 6, true, "가정값(미검증)"),
        BLE("BLE 글래스 광고", SignalType.BLE.p1, SignalType.BLE.p0, 6, false, "ScoreEngine.BLE 값, 반복 가중 없음"),
        // examguard 응시 클라이언트가 보내는 신호 (POST /exam-signal). 웹캠 창(window)과 별도로 들어온다.
        SWEEP("화면 훑기(마우스 궤적)", 0.30, 0.03, 5, false, true, "examguard 궤적 의심 점수/100, 가정값(미검증)"),
        COPY("다른 학생 정답과 일치", 0.50, 0.005, 6, false, true, "examguard AnswerCheck(2문항 이상), 제출 때 1회, 가정값(미검증)");

        final String label, note;
        final double p1, p0, cap;
        final boolean webcam;
        /** true면 웹캠 창(window)에서는 건드리지 않고 {@link #observe}로만 들어온다 (안 잡힌 창마다 감점되지 않도록). */
        final boolean external;

        Signal(String label, double p1, double p0, double cap, boolean webcam, String note) {
            this(label, p1, p0, cap, webcam, false, note);
        }

        Signal(String label, double p1, double p0, double cap, boolean webcam, boolean external, String note) {
            this.label = label; this.p1 = p1; this.p0 = p0; this.cap = cap; this.webcam = webcam;
            this.external = external; this.note = note;
        }
    }

    static final double PRIOR = 0.02, CAM_CAP = 11;
    /** 최근 5개 창 중 n번째 발생이면 ×(1+0.5(n-1)), 최대 ×2. */
    static final int REPEAT_WINDOWS = 5;
    static final double REPEAT_STEP = 0.5, REPEAT_MAX = 2;

    public record Event(String t, String label, double d) {}
    public record Part(String label, double value, double cap) {}
    public record View(double total, String band, List<Part> parts, List<Event> events) {}

    private final double[] raw = new double[Signal.values().length];
    private final List<Deque<Boolean>> history = new ArrayList<>();
    private final Deque<Event> events = new ArrayDeque<>();
    private final Set<String> notes = new HashSet<>();

    public LiveScore() {
        for (int i = 0; i < raw.length; i++) history.add(new ArrayDeque<>());
    }

    /** 창 하나를 반영한다. */
    public synchronized void window(Set<Signal> seen) {
        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        for (Signal s : Signal.values()) {
            if (s.external) continue;
            boolean x = seen.contains(s);
            Deque<Boolean> h = history.get(s.ordinal());
            h.addLast(x);
            if (h.size() > REPEAT_WINDOWS) h.removeFirst();
            long n = h.stream().filter(v -> v).count();
            double weight = x && s.webcam ? Math.min(REPEAT_MAX, 1 + REPEAT_STEP * (n - 1)) : 1;
            double d = ScoreEngine.llr(x ? 1 : 0, s.p1, s.p0) * weight;
            raw[s.ordinal()] = Mathx.clip(raw[s.ordinal()] + d, 0, s.cap);
            if (x && d > 0) {
                String label = s.label + (weight > 1 ? String.format(Locale.US, " (반복 ×%s)", weight == 2 ? "2" : "1.5") : "");
                events.addFirst(new Event(now, label, d));
                if (events.size() > 300) events.removeLast();
            }
        }
    }

    /**
     * examguard 신호 1건. x∈[0,1]은 증거의 세기(SWEEP=궤적 점수/100, COPY=0/1).
     * 웹캠 창과 같은 우도비 식·바닥 0·상한을 쓰고, 반복 가중은 쓰지 않는다(이미 누적 점수라서).
     */
    public synchronized void observe(Signal s, double x) {
        double v = Mathx.clip(x, 0, 1);
        double d = ScoreEngine.llr(v, s.p1, s.p0);
        raw[s.ordinal()] = Mathx.clip(raw[s.ordinal()] + d, 0, s.cap);
        if (d > 0) addEvent(String.format(Locale.US, "%s (x=%.2f)", s.label, v), d);
    }

    /** 감독관 참고 사항(점수 0). 같은 문장은 한 번만 남긴다 — examguard는 매 창마다 누적 목록을 보내기 때문. */
    public synchronized void note(String text) {
        if (notes.add(text)) addEvent("[참고] " + text, 0);
    }

    private void addEvent(String label, double d) {
        events.addFirst(new Event(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")), label, d));
        if (events.size() > 300) events.removeLast();
    }

    public synchronized void reset() {
        Arrays.fill(raw, 0);
        history.forEach(Deque::clear);
        events.clear();
        notes.clear();
    }

    /** 웹캠 계열 합산 상한까지 적용한 신호별 점수. */
    synchronized double[] parts() {
        double[] p = raw.clone();
        double cam = 0;
        for (Signal s : Signal.values()) if (s.webcam) cam += p[s.ordinal()];
        if (cam > CAM_CAP) for (Signal s : Signal.values()) if (s.webcam) p[s.ordinal()] *= CAM_CAP / cam;
        return p;
    }

    public synchronized double total() {
        return Mathx.logit(PRIOR) + Arrays.stream(parts()).sum();
    }

    /** 감독관 화면 범례와 같은 구간. */
    public static String band(double v) {
        return v > 6 ? "우선 확인" : v > 3 ? "확인 권장" : v > 0 ? "주의" : "정상 범위";
    }

    /** Swing 화면용 읽기 전용 스냅샷 (JSON 없이 같은 값을 준다). */
    public synchronized View view(int maxEvents) {
        double[] p = parts();
        List<Part> parts = new ArrayList<>();
        for (Signal s : Signal.values()) parts.add(new Part(s.label, p[s.ordinal()], s.cap));
        return new View(total(), band(total()), parts, events.stream().limit(maxEvents).toList());
    }

    /** 시연 페이지용 전체 상태. */
    synchronized String stateJson() {
        double[] p = parts();
        StringJoiner sig = new StringJoiner(",", "[", "]");
        for (Signal s : Signal.values())
            sig.add(String.format(Locale.US, "{\"label\":\"%s\",\"value\":%.4f,\"raw\":%.4f,\"cap\":%.0f,\"p1\":%s,\"p0\":%s,\"note\":\"%s\"}",
                    s.label, p[s.ordinal()], raw[s.ordinal()], s.cap, s.p1, s.p0, s.note));
        StringJoiner ev = new StringJoiner(",", "[", "]");
        for (Event e : events) ev.add(String.format(Locale.US, "[\"%s\",\"%s\",%.4f]", e.t(), esc(e.label()), e.d()));
        return String.format(Locale.US, "{\"total\":%.4f,\"band\":\"%s\",\"signals\":%s,\"events\":%s}", total(), band(total()), sig, ev);
    }

    /** 감독관 화면용: 좌석 번호(0부터), 점수, 구성, 최근 근거 12건. */
    synchronized String liveJson(int seat) {
        return liveJson(seat, null);
    }

    /** extraFields: 끝에 덧붙일 JSON 필드들(예: "\"age\":3"). 여러 좌석 목록에서 좌석 상태를 붙일 때 쓴다. */
    synchronized String liveJson(int seat, String extraFields) {
        String base = liveJsonBase(seat);
        return extraFields == null ? base : base.substring(0, base.length() - 1) + "," + extraFields + "}";
    }

    private String liveJsonBase(int seat) {
        double[] p = parts();
        StringJoiner parts = new StringJoiner(",", "[", "]");
        for (Signal s : Signal.values()) parts.add(String.format(Locale.US, "[\"%s\",%.4f]", s.label, p[s.ordinal()]));
        StringJoiner ev = new StringJoiner(",", "[", "]");
        events.stream().limit(12).forEach(e -> ev.add(String.format(Locale.US, "[\"%s\",\"%s\",%.4f]", e.t(), esc(e.label()), e.d())));
        return String.format(Locale.US, "{\"seat\":%d,\"total\":%.4f,\"parts\":%s,\"events\":%s}", seat, total(), parts, ev);
    }

    /** 근거 문장에 examguard 참고 사항(따옴표 등)이 들어가므로 JSON 문자열로 이스케이프한다. */
    static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.toString();
    }
}
