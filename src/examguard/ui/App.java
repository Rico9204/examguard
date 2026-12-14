package examguard.ui;

import examguard.bridge.HttpSuspicionSink;
import examguard.bridge.NullSink;
import examguard.bridge.SuspicionSink;
import examguard.suspicion.DemoServer;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * 앱 조립: 실행 방식에 따라 수험자 화면·감독관 화면을 만들고 서로 연결한다.
 * <ul>
 *   <li>{@link Mode#DEMO} (run.bat): 수험자 화면으로 시작하고, 위쪽 버튼으로 감독관 화면과 오간다. 감독 서버를 같이 켠다.</li>
 *   <li>{@link Mode#STUDENT} (run.bat student): 수험자 화면만. 감독관 화면으로 넘어갈 수 없다. 신호는 감독관 PC 서버로 보낸다.</li>
 *   <li>{@link Mode#ADMIN} (run.bat admin): 감독관 화면만 + 감독 서버. 시험은 수험자 PC에서 본다.</li>
 * </ul>
 */
public final class App {
    public enum Mode { DEMO, STUDENT, ADMIN }

    private final Mode mode;
    private final ExamRunner runner;
    private final StudentFrame student;
    private final MainFrame admin;

    private App(Mode mode) {
        this.mode = mode;
        ExamSetup setup = ExamSetup.load();
        ExamSettings settings = new ExamSettings();

        boolean serverUp = false;
        String serverError = null;
        if (mode != Mode.STUDENT) {
            // 감독 서버를 이 프로세스 안에서 같이 켠다 (실시간 감독 탭이 점수를 직접 읽고, 카메라 감지 페이지도 같은 서버를 쓴다)
            try {
                DemoServer.start();
                serverUp = true;
            } catch (java.io.IOException e) {
                // 포트 사용 중이면 BindException. 그 밖에 webcam-demo 폴더가 없을 때도 여기로 온다
                serverError = e instanceof java.net.BindException
                        ? "8787 포트를 다른 프로그램(이미 켜 둔 examguard 등)이 쓰고 있습니다." : e.getMessage();
                System.err.println("[감독 서버] 켜지 못했습니다: " + e.getMessage());
            }
        }
        admin = mode == Mode.STUDENT ? null : new MainFrame(this, setup, settings, serverUp);

        if (mode == Mode.ADMIN) {
            runner = null;
            student = null;
        } else {
            SuspicionSink sink = SuspicionSink.fromConfig(); // 감독 서버 주소를 따로 주면 그쪽으로 보낸다
            if (sink == NullSink.INSTANCE && (mode == Mode.STUDENT || serverUp)) {
                sink = new HttpSuspicionSink("http://127.0.0.1:8787/exam-signal");
            }
            System.err.println("[연동] " + sink);
            runner = new ExamRunner(setup.generator, setup.repository, sink);
            student = new StudentFrame(this, setup, runner, settings, admin);
        }

        JFrame first = student != null ? student : admin;
        first.setVisible(true);
        SwingUtilities.invokeLater(() -> setup.showQuestionFileErrors(first));
        if (serverError != null) {
            String reason = serverError;
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(first, LiveTab.SERVER_DOWN
                            + "\n원인: " + reason
                            + "\n이대로 쓰면 실시간 감독 화면에 좌석·카메라 신호가 들어오지 않습니다.",
                    "감독 서버", JOptionPane.WARNING_MESSAGE));
        }
    }

    /** Swing 스레드에서 부른다 */
    public static void start(Mode mode) {
        new App(mode);
    }

    /** 수험자 화면과 감독관 화면을 오갈 수 있는 시연 실행인가 */
    boolean demo() {
        return mode == Mode.DEMO;
    }

    /**
     * 수험자 화면에서 연 시험이 아직 진행 중인가 (감독관 전용 실행에서는 항상 false).
     * 제출 뒤 완료 화면이 떠 있는 동안도 시험 창이 닫히기 전까지는 진행 중으로 본다
     * (그 사이 화면 전환·재시작을 허용하면 진행 중인 창을 덮어 버린다).
     */
    boolean examRunning() {
        return (runner != null && runner.isRunning())
                || (student != null && student.examWindowOpen());
    }

    /** 앱을 끄기 직전에 부른다: 진행 중인 응시가 있으면 마지막 상태를 임시 저장한다. */
    void prepareExit() {
        if (runner != null) runner.saveNow();
    }

    void showStudent() {
        if (student == null) return;
        if (examRunning()) {
            // 시험 중에 입장 화면을 띄우면 시험 창을 덮고, 시작·전환 버튼도 모두 막혀 빠져나올 수 없다
            JOptionPane.showMessageDialog(admin, "시험이 진행 중입니다. 지금은 왼쪽 시험 창이 수험자 화면입니다.\n"
                    + "답안을 제출하거나 시험을 중단하면 수험자 입장 화면으로 돌아갑니다.",
                    "시험 진행 중", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (admin != null) admin.setVisible(false);
        student.setVisible(true);
        student.toFront();
    }

    void showAdmin() {
        if (admin == null || examRunning()) return; // 시험 중에는 나란히 보기가 감독 화면을 맡는다
        student.setVisible(false);
        admin.setVisible(true);
        admin.toFront();
    }
}
