package examguard.bridge;

/** 아무것도 보내지 않는 출구 (기본값). 연동을 끈 상태 = 지금과 똑같은 단독 실행. */
public final class NullSink implements SuspicionSink {
    public static final NullSink INSTANCE = new NullSink();

    private NullSink() {}

    @Override
    public void emit(ExamSignal signal) {
        // 의도적으로 비어 있음
    }

    @Override
    public String toString() {
        return "연동 꺼짐 (단독 실행)";
    }
}
