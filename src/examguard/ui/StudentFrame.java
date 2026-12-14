package examguard.ui;

import examguard.data.SessionResult;
import examguard.model.Student;
import examguard.ui.cbt.CbtExamFrame;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 수험자 화면: 수험번호를 넣고 바로 CBT 시험 창으로 들어간다. 점수·좌석·웹캠은 보이지 않는다.
 * 보호 방식·원 크기·편의 제공은 감독관 화면의 [시험 설정]을 따른다 (수험자 전용 실행에서는 기본값: 부분 표시, 90px, 편의 제공 없음).
 * 시연 실행에서는 위쪽 [감독관 화면으로] 버튼으로 감독관 화면과 오간다.
 */
public class StudentFrame extends JFrame {
    /** 수험자 화면에서 연 시험을 감독관 화면에 알린다 (시험 진행 소식 + 나란히 보기) */
    interface Host extends ExamRunner.Listener {
        /** 시험 창이 열렸다 (나란히 보기를 켰을 때만) */
        default void opened(CbtExamFrame frame, Student student) {
        }

        /** 시험 창이 닫혔다 */
        default void closed(boolean submitted) {
        }
    }

    private static final Host NO_HOST = new Host() {
    };

    private final ExamSetup setup;
    private final ExamRunner runner;
    private final ExamSettings settings;
    private final Host host;
    private final JTextField numberField = new JTextField(12);
    private final JLabel message = CbtStyle.label(" ", Font.PLAIN, 14, CbtStyle.MUTED);
    private final JButton startButton = CbtStyle.button("시험 시작", CbtStyle.NAVY, Color.WHITE);
    /** 열려 있는 시험 창. 제출 완료 화면이 떠 있는 동안도 가리키므로, 창이 닫힐 때까지 "응시 중"으로 본다 */
    private CbtExamFrame openExam;

    StudentFrame(App app, ExamSetup setup, ExamRunner runner, ExamSettings settings, Host host) {
        super("CBT 시험 · 수험자");
        this.setup = setup;
        this.runner = runner;
        this.settings = settings;
        this.host = host == null ? NO_HOST : host;

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(CbtStyle.BACKGROUND);
        JPanel head = new JPanel(new BorderLayout());
        head.setBackground(CbtStyle.NAVY);
        head.setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));
        head.add(CbtStyle.label(CbtExamFrame.EXAM_TITLE, Font.BOLD, 20, Color.WHITE), BorderLayout.WEST);
        if (app.demo()) {
            JButton toAdmin = CbtStyle.button("감독관 화면으로 ▶", Color.WHITE, CbtStyle.NAVY);
            toAdmin.setFont(CbtStyle.font(Font.BOLD, 13));
            toAdmin.addActionListener(e -> app.showAdmin());
            head.add(toAdmin, BorderLayout.EAST);
        } else {
            head.add(CbtStyle.label("수험자 입장", Font.PLAIN, 14, new Color(214, 224, 240)), BorderLayout.EAST);
        }
        root.add(head, BorderLayout.NORTH);

        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(card());
        root.add(center, BorderLayout.CENTER);
        setContentPane(root);

        startButton.setFont(CbtStyle.font(Font.BOLD, 16));
        startButton.setPreferredSize(new Dimension(160, 46));
        startButton.addActionListener(e -> start());
        numberField.addActionListener(e -> start()); // Enter로도 시작
        fill(setup.roster.get(0)); // 시연용: 첫 번호를 채워 두어 바로 [시험 시작]

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1120, 780);
        setLocationRelativeTo(null);
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        SwingUtilities.invokeLater(numberField::requestFocusInWindow);
    }

    private JPanel card() {
        JPanel c = new JPanel();
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBackground(CbtStyle.PANEL);
        c.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CbtStyle.LINE),
                BorderFactory.createEmptyBorder(32, 40, 32, 40)));
        c.add(left(CbtStyle.label("수험번호 입력", Font.BOLD, 24, CbtStyle.NAVY)));
        c.add(Box.createVerticalStrut(8));
        c.add(left(CbtStyle.label("수험표에 적힌 수험번호 8자리를 입력하고 [시험 시작]을 누르세요.", Font.PLAIN, 14, CbtStyle.MUTED)));
        c.add(Box.createVerticalStrut(20));

        numberField.setFont(CbtStyle.font(Font.PLAIN, 22));
        numberField.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CbtStyle.LINE),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        row.add(numberField, BorderLayout.CENTER);
        row.add(startButton, BorderLayout.EAST);
        c.add(left(row));
        c.add(Box.createVerticalStrut(12));
        c.add(left(message));
        c.add(Box.createVerticalStrut(16));
        c.add(left(CbtStyle.label("수험번호가 맞는데 들어가지지 않으면 손을 들어 감독관에게 알리세요.", Font.PLAIN, 13, CbtStyle.MUTED)));
        c.add(Box.createVerticalStrut(4));
        c.add(left(CbtStyle.label("시연용 수험번호: " + setup.roster.get(0).getStudentNo() + " ~ " + setup.roster.get(setup.roster.size() - 1).getStudentNo()
                + " (좌석 번호 1~" + setup.roster.size() + "만 넣어도 됩니다)", Font.PLAIN, 13, CbtStyle.NAVY_LIGHT)));
        return c;
    }

    private static <T extends Component> T left(T comp) {
        ((javax.swing.JComponent) comp).setAlignmentX(Component.LEFT_ALIGNMENT);
        return comp;
    }

    /** 시험 창이 아직 떠 있는가 (완료 화면 포함). App이 화면 전환·종료를 막는 데 쓴다 */
    boolean examWindowOpen() {
        return openExam != null && openExam.isDisplayable();
    }

    private void start() {
        if (runner.isRunning() || examWindowOpen()) return; // 이미 응시 중이거나 완료 화면이 떠 있음
        if (numberField.getText().trim().isEmpty()) {
            say("수험번호를 입력하세요.", CbtStyle.WARNING);
            numberField.requestFocusInWindow();
            return;
        }
        Student student = setup.find(numberField.getText());
        if (student == null) {
            say("등록되지 않은 수험번호입니다. 다시 확인해 주세요.", CbtStyle.WARNING);
            numberField.selectAll();
            numberField.requestFocusInWindow();
            return;
        }
        boolean[] submitted = {false};
        CbtExamFrame frame = runner.open(this, student, settings.layer, settings.radius, settings.keyboard,
                new ExamRunner.Listener() {
                    @Override
                    public void started(Student s, int questionCount) {
                        host.started(s, questionCount);
                    }

                    @Override
                    public void questionChanged(int index) {
                        host.questionChanged(index);
                    }

                    @Override
                    public void finished(SessionResult result, String savedTo) {
                        host.finished(result, savedTo); // 감독관 화면에는 결과를 바로 올린다
                        submitted[0] = true; // 입장 화면 복귀는 완료 화면을 보여 준 시험 창이 닫힐 때
                    }

                    @Override
                    public void aborted() {
                        openExam = null; // 중단은 바로 입장 화면으로 돌아간다 (창 닫힘을 기다리지 않음)
                        host.aborted();
                        back("시험을 중단했습니다. 같은 수험번호로 다시 들어오면 이어서 응시할 수 있습니다.", CbtStyle.MUTED, student);
                        host.closed(false);
                    }
                });
        if (frame == null) { // 이어서 응시 물음을 닫음: 기록은 그대로 두고 입장 화면에 남는다
            say("응시를 시작하지 않았습니다. 이전 응시 기록은 그대로 남아 있습니다.", CbtStyle.MUTED);
            numberField.requestFocusInWindow();
            return;
        }
        openExam = frame;
        frame.addWindowListener(new WindowAdapter() {
            private boolean handled;

            @Override
            public void windowClosed(WindowEvent e) {
                openExam = null; // 창이 닫혔으니 더는 응시 중이 아니다
                if (handled || !submitted[0]) return; // 중단은 aborted()에서 이미 돌아왔다
                handled = true;
                back("답안을 제출했습니다. 수고하셨습니다.", CbtStyle.NAVY, next(student));
                host.closed(true);
            }
        });
        setVisible(false);
        frame.setVisible(true);
        if (settings.sideBySide) host.opened(frame, student); // 시연: 왼쪽 시험 창, 오른쪽 실시간 감독
    }

    /**
     * 시험이 끝나면 입장 화면으로 돌아온다 (점수는 수험자에게 보여 주지 않는다).
     * 시연을 이어 가기 쉽게 다음에 쓸 수험번호를 미리 채워 둔다: 제출했으면 다음 번호, 중단했으면 같은 번호(이어서 응시).
     */
    private void back(String text, Color color, Student prefill) {
        fill(prefill);
        say(text, color);
        setVisible(true);
        numberField.requestFocusInWindow();
    }

    /** 수험번호를 채우고 전체 선택해 둔다 (바로 Enter, 또는 그대로 다른 번호를 입력) */
    private void fill(Student s) {
        numberField.setText(s.getStudentNo());
        numberField.selectAll();
    }

    /** 명단에서 다음 응시자 (마지막이면 처음으로) */
    private Student next(Student s) {
        int i = setup.roster.indexOf(s);
        return setup.roster.get((i + 1) % setup.roster.size());
    }

    private void say(String text, Color color) {
        message.setText(text);
        message.setForeground(color);
    }
}
