package examguard.ui;

import examguard.data.SessionResult;
import examguard.model.Student;
import examguard.ui.cbt.CbtExamFrame;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 감독관 화면: 시스템 소개 · 실시간 감독 · 제출 결과 · 시험 설정. 시험은 여기서 열지 않고 수험자 화면에서만 연다.
 * 시연 실행에서는 위쪽 [수험자 화면으로] 버튼으로 수험자 화면과 오간다 ({@link App}).
 * 학생별 시험지(정답 번호)는 감독관 화면에 보여 주지 않는다 — 감독관이 수험자와 짜고 답을 넘기는 통로가 되기 때문.
 */
public class MainFrame extends JFrame implements StudentFrame.Host {
    private final JTabbedPane tabs = new JTabbedPane();
    private final LiveTab live;
    private final DashboardTab results = new DashboardTab();
    private final App app;
    private Rectangle saved;
    private int savedState;
    private boolean split;

    MainFrame(App app, ExamSetup setup, ExamSettings settings, boolean serverUp) {
        super("시험 공정성 보호 시스템 · 감독관");
        this.app = app;
        live = new LiveTab(serverUp);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(CbtStyle.BACKGROUND);
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(CbtStyle.NAVY);
        bar.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 10));
        bar.add(CbtStyle.label("감독관 화면", Font.BOLD, 15, Color.WHITE), BorderLayout.WEST);
        if (app.demo()) {
            JButton toStudent = CbtStyle.button("수험자 화면으로 ▶", Color.WHITE, CbtStyle.NAVY);
            toStudent.setFont(CbtStyle.font(Font.BOLD, 13));
            toStudent.addActionListener(e -> app.showStudent());
            bar.add(toStudent, BorderLayout.EAST);
        }
        root.add(bar, BorderLayout.NORTH);

        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT); // 나란히 보기로 창이 좁아져도 탭이 여러 줄로 쌓이지 않게
        tabs.addTab("시스템 소개", new ShowcaseTab(setup)); // 발표용 첫 화면 (시험지·정답은 보여 주지 않음)
        tabs.addTab("실시간 감독", live);
        tabs.addTab("제출 결과", results);
        tabs.addTab("시험 설정", new SettingsTab(settings, app.demo()));
        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);

        // 나란히 보기 중 감독관 창을 닫으면 시험 창까지 꺼지므로, 시험 중이면 먼저 확인한다
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (app.examRunning() && JOptionPane.showConfirmDialog(MainFrame.this,
                        "시험이 진행 중입니다. 프로그램을 끄면 시험 창도 닫히고,\n"
                                + "마지막 자동 저장(최대 30초 전) 이후에 표기한 답은 사라집니다.\n\n그래도 프로그램을 끌까요?",
                        "프로그램 종료", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
                    return;
                }
                app.prepareExit(); // 진행 중이면 마지막 상태를 임시 저장하고 끈다
                System.exit(0);
            }
        });
        setSize(1120, 780);
        setLocationRelativeTo(null);
    }

    // ── 수험자 화면에서 연 시험의 소식 (StudentFrame.Host)

    @Override
    public void started(Student student, int questionCount) {
        results.sessionStarted(student, questionCount);
    }

    @Override
    public void questionChanged(int index) {
        results.setCurrentQuestion(index);
    }

    @Override
    public void finished(SessionResult result, String savedTo) {
        results.showResult(result, savedTo);
    }

    @Override
    public void aborted() {
        results.sessionAborted();
    }

    /**
     * 나란히 보기: 화면 왼쪽 60%는 시험 창, 오른쪽 40%는 이 창의 실시간 감독.
     * 카메라 창은 오른쪽 아래에 띄웠다가 카메라가 켜지면 뒤로 보낸다.
     */
    @Override
    public void opened(CbtExamFrame frame, Student student) {
        split = true;
        saved = getBounds();
        savedState = getExtendedState();
        Rectangle s = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int ew = s.width * 3 / 5;
        frame.setExtendedState(Frame.NORMAL);
        frame.setBounds(s.x, s.y, ew, s.height);
        setExtendedState(Frame.NORMAL);
        setBounds(s.x + ew, s.y, s.width - ew, s.height);
        tabs.setSelectedComponent(live);
        setVisible(true);
        frame.toFront();
        int cw = Math.min(480, s.width - ew - 40), ch = Math.min(420, s.height / 2);
        live.examStarted(student.getId(), frame, new Rectangle(s.x + s.width - cw - 20, s.y + s.height - ch - 20, cw, ch));
    }

    /** 시험 창이 닫혔다: 카메라를 끄고 창 크기를 되돌린 뒤 수험자 입장 화면으로 돌아간다. */
    @Override
    public void closed(boolean submitted) {
        if (submitted) tabs.setSelectedComponent(results); // [감독관 화면으로] 넘어오면 채점 결과부터 보이게
        if (!split) return;
        split = false;
        live.examEnded();
        setBounds(saved);
        setExtendedState(savedState);
        app.showStudent();
    }
}
