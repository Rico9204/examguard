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
import examguard.fingerprint.AnswerCheck;
import examguard.fingerprint.ExamGenerator;
import examguard.model.ExamPaper;
import examguard.model.Student;
import examguard.ui.cbt.CbtExamFrame;

import javax.swing.JOptionPane;
import javax.swing.Timer;
import java.awt.Component;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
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
    /** 베끼기 검사(AnswerCheck)용 명단 전체 시험지 — 같은 시드라 다시 만들어도 같다 */
    private final List<ExamPaper> allPapers = new ArrayList<>();
    private final Repository repository;
    /** 감독 서버 연동 출구. NullSink = 단독 실행 */
    private final SuspicionSink sink;
    private final AutoSaveStore autoSave = new AutoSaveStore(Paths.get("data", "autosave"));
    private final Timer signalTimer = new Timer(SIGNAL_CHECK_MS, e -> emitWindow());

    private ExamSession current;
    private Listener listener;
    /** 마지막으로 보낸 경과 분 (-1 = 아직 안 보냄) */
    private int lastSignalMinute = -1;

    ExamRunner(List<Student> roster, ExamGenerator generator, Repository repository, SuspicionSink sink) {
        this.generator = generator;
        this.repository = repository;
        this.sink = sink;
        for (Student s : roster) allPapers.add(generator.generate(s));
    }

    boolean isRunning() {
        return current != null;
    }

    /**
     * 시험 창을 만든다 (아직 보이지 않음: 부른 쪽이 배치한 뒤 setVisible).
     * 제출하지 않은 기록이 있으면 이어서 응시할지 parent 위에 묻는다.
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
            else autoSave.delete(student.getStudentNo());
        }

        listener = l;
        current = session;
        lastSignalMinute = -1;
        l.started(student, paper.getVariants().size());
        CbtExamFrame frame = new CbtExamFrame(session, layer, radius,
                l::questionChanged, this::finish, this::aborted, this::autosave);
        if (sink != NullSink.INSTANCE) signalTimer.restart(); // 단독 실행이면 타이머도 돌리지 않는다
        return frame;
    }

    /** 답안을 제출하면 호출된다: 채점, 검사, 저장, 감독 서버에 제출 신호 */
    private void finish(ExamSession session) {
        ExamPaper paper = session.getPaper();
        int score = paper.grade(session.getAnswers());
        List<String> foreign = AnswerCheck.findForeignAnswers(paper, session.getAnswers(), allPapers);
        long[] times = session.getTimeSpentMs();
        List<String> flags = new ArrayList<>(ReviewAdvisor.advise(paper, session.getAnswers(), times,
                foreign, session.isKeyboardMode()));
        flags.addAll(session.getSupervisorNotes()); // 깜빡임 끄기 사용 시각 등
        SessionResult result = new SessionResult(paper, session.getAnswers(), score, foreign,
                flags, times, session.isKeyboardMode(), session.getStartedAt(), System.currentTimeMillis());
        autoSave.delete(paper.getStudent().getStudentNo());

        String savedTo;
        try {
            savedTo = repository.save(result).toString();
        } catch (IOException ex) {
            savedTo = "저장 실패: " + ex.getMessage();
        }
        stopSignals();
        sink.emit(ExamSignal.submitted(seatOf(session), elapsedMinute(session), result));
        Listener l = listener;
        listener = null;
        l.finished(result, savedTo);
    }

    private void aborted() {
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

    /** 시험 시작 직후와 매 분: 좌석 유지와 응시 중 사건 기록을 감독 서버로 보낸다 (판정 아님, 신호만) */
    private void emitWindow() {
        ExamSession session = current;
        if (session == null || !session.isStarted()) return; // 안내 화면 단계는 건너뜀
        int minute = elapsedMinute(session);
        if (minute == lastSignalMinute) return;
        lastSignalMinute = minute;
        sink.emit(ExamSignal.window(seatOf(session), minute, session.getSupervisorNotes()));
    }

    private void stopSignals() {
        signalTimer.stop();
        current = null;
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
