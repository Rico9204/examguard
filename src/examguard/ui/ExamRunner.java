package examguard.ui;

import examguard.analysis.ReviewAdvisor;
import examguard.bridge.ExamSignal;
import examguard.bridge.NullSink;
import examguard.bridge.SuspicionSink;
import examguard.data.AutoSaveStore;
import examguard.data.Repository;
import examguard.data.SessionResult;
import examguard.display.ProtectionLayer;
import examguard.exam.ExamSession;
import examguard.fingerprint.ExamGenerator;
import examguard.model.ExamPaper;
import examguard.model.Student;
import examguard.ui.cbt.CbtExamFrame;

import javax.swing.JOptionPane;
import javax.swing.Timer;
import java.awt.Component;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.List;

/**
 * 시험 한 번을 처음부터 끝까지 진행한다: 시험지 만들기, 이어서 응시, CBT 시험 창, 임시 저장,
 * 감독 서버 신호, 채점·검사·저장. 화면 배치는 하지 않는다.
 * 수험자 화면(StudentFrame)이 쓴다. 설정은 감독관 화면의 [시험 설정](ExamSettings)에서 온다.
 */
final class ExamRunner {
    /**
     * 신호를 보낼지 확인하는 간격. 보내는 것은 시험 시작 직후 1번, 그 뒤로 경과 분이 바뀔 때마다(1분 창).
     * 60초 타이머로 하면 안내 화면에 머문 시간만큼 첫 신호가 늦어져 감독관 화면에 좌석이 1분 넘게 안 보였다.
     */
    private static final int SIGNAL_CHECK_MS = 5_000;

    /** 시험 진행 중 알림. 필요한 것만 구현한다. */
    interface Listener {
        default void started(Student student, int questionCount) {
        }

        default void questionChanged(int index) {
        }

        default void finished(SessionResult result, String savedTo) {
        }

        default void aborted() {
        }
    }

    private final ExamGenerator generator;
    private final Repository repository;
    /** 감독 서버 연동 출구. NullSink = 단독 실행 */
    private final SuspicionSink sink;
    private final AutoSaveStore autoSave = new AutoSaveStore(Paths.get("data", "autosave"));
    private final Timer signalTimer = new Timer(SIGNAL_CHECK_MS, e -> emitWindow());

    private ExamSession current;
    /** 진행 중인 시험 창 (대화상자 부모용). 끝나면 지운다 */
    private CbtExamFrame currentFrame;
    private Listener listener;
    /** 마지막으로 보낸 경과 분 (-1 = 아직 안 보냄) */
    private int lastSignalMinute = -1;

    ExamRunner(ExamGenerator generator, Repository repository, SuspicionSink sink) {
        this.generator = generator;
        this.repository = repository;
        this.sink = sink;
    }

    boolean isRunning() {
        return current != null;
    }

    /**
     * 시험 창을 만든다 (아직 보이지 않음: 부른 쪽이 배치한 뒤 setVisible).
     * 제출하지 않은 기록이 있으면 이어서 응시할지 parent 위에 묻는다.
     * 그 물음을 Esc·X로 닫으면 기록을 지우지 않고 null을 돌려준다 (시험을 열지 않음).
     */
    CbtExamFrame open(Component parent, Student student, ProtectionLayer layer, int radius, boolean keyboard,
                      Listener l) {
        ExamPaper paper = generator.generate(student);
        ExamSession session = new ExamSession(paper, generator.getBank().getExamMinutes() * 60,
                String.format("%02d", student.getId()), keyboard);

        // 정전·오류로 꺼졌던 응시가 있으면 이어서 응시할지 묻는다
        AutoSaveStore.Progress saved = autoSave.load(student.getStudentNo());
        if (saved != null) {
            int ok = JOptionPane.showConfirmDialog(parent, String.format(
                    "%s의 제출되지 않은 응시 기록이 있습니다.%n표기한 문제 %d개, 경과 시간 %d분 %d초%n%n이어서 응시할까요? "
                    + "([아니요]를 누르면 기록을 지우고 처음부터 시작합니다)",
                    student, saved.answers.size(), saved.elapsedSeconds / 60, saved.elapsedSeconds % 60),
                    "이어서 응시", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (ok == JOptionPane.YES_OPTION) session.restore(saved.answers, saved.elapsedSeconds, saved.timeSpentMs);
            else if (ok == JOptionPane.NO_OPTION) autoSave.delete(student.getStudentNo());
            else return null; // 창을 닫음: 실수일 수 있으므로 기록을 지우지 않고 취소
        }

        listener = l;
        current = session;
        lastSignalMinute = -1;
        l.started(student, paper.getVariants().size());
        CbtExamFrame frame = new CbtExamFrame(session, layer, radius,
                l::questionChanged, this::finish, this::aborted, this::autosave);
        currentFrame = frame;
        if (sink != NullSink.INSTANCE) signalTimer.restart(); // 단독 실행이면 타이머도 돌리지 않는다
        return frame;
    }

    /** 진행 중인 시험이 있으면 지금 상태를 임시 저장한다 (예: 감독관 창을 닫아 앱을 끄기 직전). */
    void saveNow() {
        ExamSession session = current;
        if (session != null && session.isStarted()) autosave(session);
    }

    /** 답안을 제출하면 호출된다: 채점, 검사, 저장, 감독 서버에 제출 신호 */
    private void finish(ExamSession session) {
        if (listener == null) return; // 이미 끝난 시험 (중복 호출)
        ExamPaper paper = session.getPaper();
        int score = paper.grade(session.getAnswers());
        long[] times = session.getTimeSpentMs();
        List<String> flags = ReviewAdvisor.advise(paper, session.getAnswers(), times,
                session.isKeyboardMode());
        SessionResult result = new SessionResult(paper, session.getAnswers(), score,
                flags, times, session.isKeyboardMode(), session.getStartedAt(), System.currentTimeMillis());
        String savedTo;
        try {
            savedTo = repository.save(result).toString();
            autoSave.delete(paper.getStudent().getStudentNo()); // 결과가 안전하게 저장된 뒤에만 임시 저장을 지운다
        } catch (IOException ex) {
            // 결과 저장 실패: 임시 저장(답안)을 남겨 두어 복구할 수 있게 하고 감독관에게 알린다
            autosave(session);
            savedTo = "저장 실패: " + ex.getMessage();
            JOptionPane.showMessageDialog(currentFrame, "응시 결과를 저장하지 못했습니다: " + ex.getMessage()
                            + "\n답안은 임시 저장 파일(data/autosave)에 남아 있습니다. 감독관에게 알리세요.",
                    "결과 저장 실패", JOptionPane.ERROR_MESSAGE);
        }
        stopSignals();
        sink.emit(ExamSignal.submitted(seatOf(session), elapsedMinute(session), result));
        Listener l = listener;
        listener = null;
        l.finished(result, savedTo);
    }

    private void aborted() {
        if (listener == null) return; // 이미 제출된 시험 (중단 확인 중에 시간이 끝난 경우)
        stopSignals();
        Listener l = listener;
        listener = null;
        l.aborted();
    }

    private void autosave(ExamSession session) {
        try {
            autoSave.save(session);
        } catch (IOException ex) {
            System.err.println("[임시 저장 실패] " + ex.getMessage());
        }
    }

    /** 시험 시작 직후와 매 분: 좌석 유지 신호를 감독 서버로 보낸다 (판정 아님, 신호만) */
    private void emitWindow() {
        ExamSession session = current;
        if (session == null || !session.isStarted()) return; // 안내 화면 단계는 건너뜀
        int minute = elapsedMinute(session);
        if (minute == lastSignalMinute) return;
        lastSignalMinute = minute;
        sink.emit(ExamSignal.window(seatOf(session), minute));
    }

    private void stopSignals() {
        signalTimer.stop();
        current = null;
        currentFrame = null;
    }

    /** 좌석 번호 = 응시자 번호 (합의 전 가정. 좌석↔응시번호 매핑표가 정해지면 여기만 바꾼다) */
    static int seatOf(ExamSession session) {
        return session.getPaper().getStudent().getId();
    }

    /** 경과 분. 이어서 응시한 경우도 맞도록 남은 시간으로 계산한다 */
    private static int elapsedMinute(ExamSession session) {
        return Math.max(0, session.getDurationSeconds() - session.getRemainingSeconds()) / 60;
    }
}
