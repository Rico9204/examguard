package examguard.bridge;

/**
 * 의심 신호를 "어딘가로" 내보내는 출구. examguard는 증거를 만들 뿐 판정하지 않으며,
 * 여러 좌석의 신호를 합쳐 순위를 내는 일은 받는 쪽(감독 서버)이 한다. (docs/integration-design.md)
 *
 * 기본값은 {@link NullSink}라서 설정이 없으면 지금처럼 서버 없이 단독 실행된다.
 * 연동을 켜려면 실행할 때 주소를 준다:
 *   java -Dexamguard.signal.url=http://127.0.0.1:8787/exam-signal -cp out examguard.Main
 *   (또는 환경 변수 EXAMGUARD_SIGNAL_URL)
 */
public interface SuspicionSink {
    String PROPERTY = "examguard.signal.url";
    String ENV = "EXAMGUARD_SIGNAL_URL";

    /** 신호 하나를 보낸다. 시험 진행을 막으면 안 되므로 실패해도 예외를 던지지 않는다. */
    void emit(ExamSignal signal);

    /** 실행 설정(시스템 속성 → 환경 변수 순)으로 출구를 고른다. 설정이 없으면 NullSink. */
    static SuspicionSink fromConfig() {
        String url = System.getProperty(PROPERTY);
        if (url == null || url.trim().isEmpty()) url = System.getenv(ENV);
        if (url == null || url.trim().isEmpty()) return NullSink.INSTANCE;
        try {
            return new HttpSuspicionSink(url.trim());
        } catch (IllegalArgumentException e) {
            System.err.println("[연동] 주소가 잘못되어 신호 전송을 끕니다: " + e.getMessage());
            return NullSink.INSTANCE;
        }
    }
}
