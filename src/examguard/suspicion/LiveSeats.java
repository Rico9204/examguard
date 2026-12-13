package examguard.suspicion;

import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 감독관 화면의 실시간 좌석들. 좌석마다 {@link LiveScore}를 따로 둔다.
 *
 *  - examguard 응시 클라이언트 신호(/exam-signal)는 신호에 적힌 좌석으로 간다. 응시자 PC가 여러 대면 좌석도 여러 개.
 *  - 웹캠 시연 신호(/window)는 웹캠 페이지가 /seat 로 고른 좌석으로 간다.
 *    같은 좌석 번호면 한 좌석에 합쳐진다(같은 응시자의 웹캠 + 응시 클라이언트).
 *  - 신호가 keepMs 넘게 끊긴 좌석은 화면에서 뺀다. 단, 답안을 제출한 좌석은 남긴다(제출 때 온 COPY 근거를 잃지 않도록).
 *
 * HTTP와 분리해 두어 서버 없이 SelfTest로 점검한다. 좌석 번호는 0부터(화면의 S 배열 순서).
 */
public final class LiveSeats {
    /** 실시간 감독은 시험장 한 곳(5행 × 8열 = 40석)을 가정한다. 응시자 번호 1~40 = 좌석 번호. 합성 실험(Simulation.N)과는 별개. */
    public static final int ROOM_ROWS = 5, ROOM_COLS = 8, ROOM_SEATS = ROOM_ROWS * ROOM_COLS;

    static final class Seat {
        final LiveScore score = new LiveScore();
        volatile long webcamAt, examAt;
        volatile boolean submitted;
        volatile int examMinute = -1;
    }

    private final Map<Integer, Seat> seats = new ConcurrentHashMap<>();
    private final long keepMs;
    /** 웹캠 페이지가 좌석을 고르기 전에 온 창은 여기에 쌓는다(웹캠 시연 단독 사용). */
    private final LiveScore unlinked = new LiveScore();
    private volatile int webcamSeat = -1;

    LiveSeats(long keepMs) {
        this.keepMs = keepMs;
    }

    private Seat seat(int idx) {
        return seats.computeIfAbsent(idx, k -> new Seat());
    }

    /** 웹캠 페이지가 이 좌석을 보고 있다고 알림(1초마다). */
    public void linkWebcam(int idx, long now) {
        webcamSeat = idx;
        seat(idx).webcamAt = now;
    }

    /** 웹캠 창·초기화가 들어갈 점수. */
    public LiveScore webcamScore() {
        int s = webcamSeat;
        return s < 0 ? unlinked : seat(s).score;
    }

    /** examguard 신호 1건. 모르는 신호 이름은 무시한다(보내는 쪽에 신호가 추가돼도 서버가 깨지지 않도록). */
    void applyExam(ExamSignalMessage m, long now) {
        Seat s = seat(m.seat() - 1);
        for (Map.Entry<String, Double> e : m.signals().entrySet()) {
            LiveScore.Signal sig = examSignal(e.getKey());
            if (sig != null) s.score.observe(sig, e.getValue());
        }
        for (String f : m.flags()) s.score.note(f);
        if (m.isFinal()) {
            s.score.note("답안 제출 (" + m.t() + "분)");
            s.submitted = true;
        }
        s.examMinute = m.t();
        s.examAt = now;
    }

    private static LiveScore.Signal examSignal(String name) {
        for (LiveScore.Signal s : LiveScore.Signal.values()) if (s.external && s.name().equals(name)) return s;
        return null;
    }

    private boolean visible(Seat s, long now) {
        return s.submitted || now - Math.max(s.webcamAt, s.examAt) <= keepMs;
    }

    /** 화면에 보일 좌석 수 */
    int visibleCount(long now) {
        int n = 0;
        for (Seat s : seats.values()) if (visible(s, now)) n++;
        return n;
    }

    /** 화면에 보일 좌석 1개의 값. seat은 0부터, ageSec은 마지막 수신 후 초. */
    public record View(int seat, LiveScore.View score, long ageSec, boolean webcam, boolean exam, boolean submitted, int minute) {}

    public java.util.List<View> views(long now) {
        java.util.List<View> out = new java.util.ArrayList<>();
        for (Map.Entry<Integer, Seat> e : new TreeMap<>(seats).entrySet()) {
            Seat s = e.getValue();
            if (!visible(s, now)) continue;
            long last = Math.max(s.webcamAt, s.examAt);
            out.add(new View(e.getKey(), s.score.view(12), Math.round((now - last) / 1000.0),
                    now - s.webcamAt <= keepMs, s.examAt > 0, s.submitted, s.examMinute));
        }
        return out;
    }

    /**
     * {"live":[{seat,total,parts,events, age, webcam, exam, submitted, minute}, ...]} 좌석 번호순.
     * age = 마지막 수신 후 초, webcam = 웹캠이 지금 연결됨, exam = 응시 클라이언트 신호를 받은 적 있음.
     */
    String json(long now) {
        StringJoiner list = new StringJoiner(",", "{\"live\":[", "]}");
        for (Map.Entry<Integer, Seat> e : new TreeMap<>(seats).entrySet()) {
            Seat s = e.getValue();
            if (!visible(s, now)) continue;
            long last = Math.max(s.webcamAt, s.examAt);
            list.add(s.score.liveJson(e.getKey(), String.format(
                    "\"age\":%d,\"webcam\":%b,\"exam\":%b,\"submitted\":%b,\"minute\":%d",
                    Math.round((now - last) / 1000.0), now - s.webcamAt <= keepMs, s.examAt > 0, s.submitted, s.examMinute)));
        }
        return list.toString();
    }
}
