package examguard.ui;

import examguard.data.SessionResult;
import examguard.display.PlainLayer;
import examguard.display.ProtectionLayer;
import examguard.display.ZeroInfoSpotlightLayer;
import examguard.model.Student;
import examguard.ui.cbt.CbtExamFrame;

import javax.swing.Box;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.List;

/**
 * 감독관 모드 ① 응시 시작: 감독관이 응시자와 보호 방식을 정하고 이 PC에서 CBT 시험 창을 연다 (시연용).
 * 실제 시험장에서는 수험자 PC가 수험자 모드로 시험 창을 연다. 시험 진행 자체는 {@link ExamRunner}가 맡는다.
 */
public class ExamTab extends JPanel {
    private final ExamRunner runner;
    private final DashboardTab dashboard;

    private final JComboBox<Student> studentBox;
    private final JComboBox<ProtectionLayer> layerBox;
    private final JSlider radiusSlider = new JSlider(40, 220, 90);
    private final JButton openButton = new JButton("CBT 시험 창 열기");
    private final JCheckBox keyboardBox = new JCheckBox("방향키 이동 허용 (편의 제공)");
    private final JCheckBox splitBox = new JCheckBox("나란히 보기 (시험 창 + 감독 화면 + 웹캠)", true);
    private final JLabel status = new JLabel(" ", SwingConstants.CENTER);

    private CbtExamFrame examFrame;
    private SplitView splitView;
    /** 지금 시험 창을 나란히 보기로 열었는지 */
    private boolean splitOpen;

    /** 시험 창을 열고 닫을 때 화면 배치를 맡는 쪽 (MainFrame) */
    interface SplitView {
        /** 시험 창을 보이기 직전. seat은 1부터 */
        void opened(CbtExamFrame frame, int seat);

        void closed(boolean submitted);
    }

    ExamTab(List<Student> roster, ExamRunner runner, DashboardTab dashboard) {
        this.runner = runner;
        this.dashboard = dashboard;

        setLayout(new BorderLayout(8, 8));
        setBorder(new EmptyBorder(10, 10, 10, 10));

        studentBox = new JComboBox<>(roster.toArray(new Student[0]));
        layerBox = new JComboBox<>(new ProtectionLayer[]{new ZeroInfoSpotlightLayer(), new PlainLayer()});
        layerBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof ProtectionLayer) setText(((ProtectionLayer) value).getName());
                return this;
            }
        });
        radiusSlider.setPreferredSize(new Dimension(150, radiusSlider.getPreferredSize().height));
        radiusSlider.addChangeListener(e -> {
            if (examFrame != null) examFrame.setRadius(radiusSlider.getValue());
        });
        openButton.setFont(openButton.getFont().deriveFont(Font.BOLD, 14f));
        openButton.addActionListener(e -> openExam());

        JPanel setup = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        setup.add(new JLabel("응시자"));
        setup.add(studentBox);
        setup.add(Box.createHorizontalStrut(10));
        setup.add(new JLabel("보호 방식"));
        setup.add(layerBox);
        setup.add(Box.createHorizontalStrut(10));
        setup.add(new JLabel("보이는 원 크기"));
        setup.add(radiusSlider);
        splitBox.setToolTipText("화면을 나눠 왼쪽에 시험 창, 오른쪽에 감독 화면과 웹캠을 띄웁니다. 웹캠은 크롬이나 엣지 창으로 켜집니다.");
        keyboardBox.setToolTipText("마우스를 쓰기 어려운 수험자(편의 제공 신청자)에게만 켜세요.");
        // 한 줄 FlowLayout은 줄바꿈이 안 돼 좁은 창·고배율 화면에서 버튼이 잘리므로 둘째 줄로 분리
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.add(keyboardBox);
        actions.add(splitBox);
        actions.add(openButton);
        JPanel top = new JPanel(new GridLayout(0, 1, 0, 6));
        top.add(setup);
        top.add(actions);
        add(top, BorderLayout.NORTH);

        JLabel guide = new JLabel("<html><div style='text-align:center; width:600px'>"
                + "<h2>응시 시작 (시연용)</h2>"
                + "<p>응시자와 보호 방식을 고른 뒤 <b>[CBT 시험 창 열기]</b>를 누르세요.</p><br>"
                + "<p>시험 창은 수험자 정보 확인, 안내사항, 문제 풀이, 답안 제출 순서로 진행됩니다.</p><br>"
                + "<p style='color:gray'>진행 상황과 제출 결과는 ② 감독 대시보드에서 볼 수 있습니다.<br>"
                + "실제 시험장에서는 수험자 PC에서 수험자 모드로 시험을 엽니다.</p>"
                + "</div></html>", SwingConstants.CENTER);
        add(guide, BorderLayout.CENTER);

        status.setFont(status.getFont().deriveFont(Font.BOLD, 14f));
        add(status, BorderLayout.SOUTH);
    }

    void setSplitView(SplitView v) {
        splitView = v;
    }

    private void openExam() {
        if (runner.isRunning()) return;
        Student student = (Student) studentBox.getSelectedItem();
        boolean keyboard = keyboardBox.isSelected();
        examFrame = runner.open(this, student, (ProtectionLayer) layerBox.getSelectedItem(), radiusSlider.getValue(),
                keyboard, new ExamRunner.Listener() {
                    @Override
                    public void started(Student s, int questionCount) {
                        dashboard.sessionStarted(s, questionCount);
                    }

                    @Override
                    public void questionChanged(int index) {
                        dashboard.setCurrentQuestion(index);
                    }

                    @Override
                    public void finished(SessionResult result, String savedTo) {
                        dashboard.showResult(result, savedTo);
                        closed(true);
                        status.setText("제출 완료: " + result.getPaper().getStudent() + ". 결과는 ② 감독 대시보드에서 볼 수 있습니다.");
                    }

                    @Override
                    public void aborted() {
                        dashboard.sessionAborted();
                        closed(false);
                        status.setText("시험을 중단했습니다. 답안은 제출되지 않고 저장되었으며, 같은 응시자로 다시 열면 이어서 응시할 수 있습니다.");
                    }
                });
        splitOpen = splitView != null && splitBox.isSelected();
        if (splitOpen) splitView.opened(examFrame, student.getId());
        examFrame.setVisible(true);
        setControlsEnabled(false);
        status.setText("응시 중: " + student + (keyboard ? "  [편의 제공]" : ""));
    }

    private void closed(boolean submitted) {
        examFrame = null;
        setControlsEnabled(true);
        if (splitOpen) {
            splitOpen = false;
            splitView.closed(submitted);
        }
    }

    private void setControlsEnabled(boolean enabled) {
        studentBox.setEnabled(enabled);
        layerBox.setEnabled(enabled);
        keyboardBox.setEnabled(enabled);
        splitBox.setEnabled(enabled);
        openButton.setEnabled(enabled);
    }
}
