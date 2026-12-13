package examguard.ui;

import examguard.bridge.HttpSuspicionSink;
import examguard.bridge.NullSink;
import examguard.bridge.SuspicionSink;
import examguard.data.SessionResult;
import examguard.display.ZeroInfoSpotlightLayer;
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

/**
 * 수험자 모드: 수험번호를 넣고 바로 CBT 시험 창으로 들어간다. 감독관 탭(점수·좌석·웹캠)은 없다.
 * 보호 방식은 부분 표시(원)로 고정이고, 편의 제공(방향키 이동)은 감독관 모드에서만 켤 수 있다.
 * 감독 서버(감독관 모드가 켬)로 신호를 보낸다. 서버가 꺼져 있어도 시험은 그대로 진행된다.
 */
public class StudentFrame extends JFrame {
    /** 기본 원 크기 (감독관 모드 ① 탭의 기본값과 같다) */
    private static final int RADIUS = 90;

    private final ExamSetup setup;
    private final ExamRunner runner;
    private final JTextField numberField = new JTextField(12);
    private final JLabel message = CbtStyle.label(" ", Font.PLAIN, 14, CbtStyle.MUTED);
    private final JButton startButton = CbtStyle.button("시험 시작", CbtStyle.NAVY, Color.WHITE);

    public StudentFrame(ExamSetup setup) {
        super("CBT 시험 · 수험자");
        this.setup = setup;
        SuspicionSink sink = SuspicionSink.fromConfig(); // 감독 서버 주소를 따로 주면 그쪽으로 보낸다
        if (sink == NullSink.INSTANCE) sink = new HttpSuspicionSink("http://127.0.0.1:8787/exam-signal");
        System.err.println("[연동] " + sink);
        runner = new ExamRunner(setup.roster, setup.generator, setup.repository, sink);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(CbtStyle.BACKGROUND);
        JPanel head = new JPanel(new BorderLayout());
        head.setBackground(CbtStyle.NAVY);
        head.setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));
        head.add(CbtStyle.label(CbtExamFrame.EXAM_TITLE, Font.BOLD, 20, Color.WHITE), BorderLayout.WEST);
        head.add(CbtStyle.label("수험자 입장", Font.PLAIN, 14, new Color(214, 224, 240)), BorderLayout.EAST);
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

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1120, 780);
        setLocationRelativeTo(null);
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        SwingUtilities.invokeLater(() -> {
            setup.showQuestionFileErrors(this);
            numberField.requestFocusInWindow();
        });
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
        return c;
    }

    private static <T extends Component> T left(T comp) {
        ((javax.swing.JComponent) comp).setAlignmentX(Component.LEFT_ALIGNMENT);
        return comp;
    }

    private void start() {
        if (runner.isRunning()) return;
        Student student = setup.find(numberField.getText());
        if (student == null) {
            say("등록되지 않은 수험번호입니다. 다시 확인해 주세요.", CbtStyle.WARNING);
            numberField.selectAll();
            numberField.requestFocusInWindow();
            return;
        }
        CbtExamFrame frame = runner.open(this, student, new ZeroInfoSpotlightLayer(), RADIUS, false,
                new ExamRunner.Listener() {
                    @Override
                    public void finished(SessionResult result, String savedTo) {
                        back("답안을 제출했습니다. 수고하셨습니다.", CbtStyle.NAVY);
                    }

                    @Override
                    public void aborted() {
                        back("시험을 중단했습니다. 같은 수험번호로 다시 들어오면 이어서 응시할 수 있습니다.", CbtStyle.MUTED);
                    }
                });
        setVisible(false);
        frame.setVisible(true);
    }

    /** 시험이 끝나면 입장 화면으로 돌아온다 (점수는 수험자에게 보여 주지 않는다) */
    private void back(String text, Color color) {
        numberField.setText("");
        say(text, color);
        setVisible(true);
        numberField.requestFocusInWindow();
    }

    private void say(String text, Color color) {
        message.setText(text);
        message.setForeground(color);
    }
}
