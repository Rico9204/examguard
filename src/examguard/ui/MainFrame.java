package examguard.ui;

import examguard.bridge.HttpSuspicionSink;
import examguard.bridge.NullSink;
import examguard.bridge.SuspicionSink;
import examguard.suspicion.DemoServer;
import examguard.ui.cbt.CbtExamFrame;

import javax.swing.JFrame;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;

/**
 * 감독관 모드 메인 창: 소개 탭 + 탭 다섯 개. 객체들을 만들어 각 탭에 연결(주입)한다.
 * 수험자 모드는 {@link StudentFrame}이 맡는다.
 * 학생별 시험지(정답 번호)는 감독관 화면에 보여 주지 않는다 — 감독관이 수험자와 짜고 답을 넘기는 통로가 되기 때문.
 */
public class MainFrame extends JFrame {
    public MainFrame(ExamSetup setup) {
        super("시험 공정성 보호 시스템 · 감독관");

        DashboardTab dashboard = new DashboardTab();
        // 감독 서버를 이 프로세스 안에서 같이 켠다 (감독관·웹캠 탭이 점수를 직접 읽고, 카메라 감지 페이지도 같은 서버를 쓴다)
        boolean serverUp = true;
        try {
            DemoServer.start();
        } catch (java.io.IOException e) {
            serverUp = false;
            System.err.println("[감독 서버] 켜지 못했습니다: " + e.getMessage());
        }
        SuspicionSink sink = SuspicionSink.fromConfig(); // 주소를 따로 주면 그쪽으로 보낸다
        if (sink == NullSink.INSTANCE && serverUp) sink = new HttpSuspicionSink("http://127.0.0.1:8787/exam-signal");
        System.err.println("[연동] " + sink);
        ExamTab exam = new ExamTab(setup.roster, new ExamRunner(setup.roster, setup.generator, setup.repository, sink), dashboard);

        SideBySideTab side = new SideBySideTab();
        JTabbedPane tabs = new JTabbedPane();
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT); // 나란히 보기로 창이 좁아져도 탭이 여러 줄로 쌓이지 않게
        tabs.addTab("시스템 소개", new ShowcaseTab()); // 발표용 첫 화면 (시험지·정답은 보여 주지 않음)
        tabs.addTab("① 응시 시작", exam);
        tabs.addTab("② 감독 대시보드", dashboard);
        tabs.addTab("③ 감독관 확인 (좌석)", new SupervisorTab());
        tabs.addTab("④ 웹캠 시연", new WebcamTab(serverUp));
        tabs.addTab("⑤ 나란히 보기", side);
        setContentPane(tabs);
        exam.setSplitView(new ExamTab.SplitView() {
            private Rectangle saved;
            private int savedState;

            /** 화면 왼쪽 60%는 시험 창, 오른쪽 40%는 이 창. 카메라 창은 오른쪽 아래에 띄웠다가 카메라가 켜지면 뒤로 보낸다. */
            @Override
            public void opened(CbtExamFrame frame, int seat) {
                saved = getBounds();
                savedState = getExtendedState();
                Rectangle s = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
                int ew = s.width * 3 / 5;
                frame.setExtendedState(Frame.NORMAL);
                frame.setBounds(s.x, s.y, ew, s.height);
                setExtendedState(Frame.NORMAL);
                setBounds(s.x + ew, s.y, s.width - ew, s.height);
                tabs.setSelectedComponent(side);
                int cw = Math.min(480, s.width - ew - 40), ch = Math.min(420, s.height / 2);
                side.start(seat, frame, new Rectangle(s.x + s.width - cw - 20, s.y + s.height - ch - 20, cw, ch));
            }

            @Override
            public void closed(boolean submitted) {
                side.stop();
                setBounds(saved);
                setExtendedState(savedState);
                tabs.setSelectedComponent(submitted ? dashboard : exam); // 제출했으면 채점 결과를 보여 준다
            }
        });

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1120, 780);
        setLocationRelativeTo(null);
        SwingUtilities.invokeLater(() -> setup.showQuestionFileErrors(this));
    }
}
