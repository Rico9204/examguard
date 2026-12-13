package examguard.ui;

import examguard.data.SessionResult;
import examguard.model.ExamPaper;
import examguard.model.Student;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Font;

/**
 * 감독관 화면: 진행 중인 응시와 최근 제출 결과(점수, 확인 권장 항목, 문항별 머문 시간)를 보여 준다.
 * 학생 화면에는 표시하지 않는다. 마우스 궤적 의심 점수는 정량 근거가 부족해 2026-12-13에 제거했다.
 */
public class DashboardTab extends JPanel {
    private final JLabel sessionLabel = new JLabel(" ");
    private final JTextArea resultArea = new JTextArea(9, 40);

    private String studentText;
    private int questionCount;
    private int currentQuestion = -1;

    public DashboardTab() {
        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(10, 10, 10, 10));

        sessionLabel.setFont(sessionLabel.getFont().deriveFont(Font.BOLD, 16f));
        add(sessionLabel, BorderLayout.NORTH);

        resultArea.setEditable(false);
        resultArea.setLineWrap(true);
        resultArea.setWrapStyleWord(true);
        resultArea.setFont(resultArea.getFont().deriveFont(14f));
        resultArea.setText("제출된 시험이 없습니다.");
        JScrollPane resultScroll = new JScrollPane(resultArea);
        resultScroll.setBorder(BorderFactory.createTitledBorder("최근 제출 결과"));
        add(resultScroll, BorderLayout.CENTER);

        refresh();
    }

    public void sessionStarted(Student student, int questions) {
        studentText = student.toString();
        questionCount = questions;
        currentQuestion = 0;
        resultArea.setText("시험 진행 중…");
        refresh();
    }

    public void sessionAborted() {
        studentText = null;
        resultArea.setText("시험이 중단되었습니다 (답안 미제출).");
        refresh();
    }

    public void setCurrentQuestion(int index) {
        currentQuestion = index;
        refresh();
    }

    public void showResult(SessionResult r, String savedTo) {
        studentText = null;
        ExamPaper p = r.getPaper();
        StringBuilder sb = new StringBuilder();
        sb.append("응시자: ").append(p.getStudent())
          .append(r.isKeyboardMode() ? "  [편의 제공 모드]" : "").append('\n');
        sb.append("점수: ").append(r.getScore()).append(" / ").append(p.getMaxScore()).append("\n\n");

        sb.append("▶ 감독관 확인 권장 (판정 아님)\n");
        if (r.getReviewFlags().isEmpty()) {
            sb.append("  특이사항 없음\n");
        } else {
            for (String f : r.getReviewFlags()) sb.append("  ⚠ ").append(f).append('\n');
        }

        sb.append("\n문항별 머문 시간: ");
        long[] times = r.getTimeSpentMs();
        for (int i = 0; i < times.length; i++) {
            sb.append(i > 0 ? " · " : "").append(i + 1).append("번 ").append(times[i] / 1000).append("초");
        }
        sb.append("\n저장: ").append(savedTo);
        resultArea.setText(sb.toString());
        resultArea.setCaretPosition(0);
        refresh();
    }

    private void refresh() {
        sessionLabel.setText(studentText == null ? "진행 중인 시험 없음" :
                "응시자 " + studentText + "  ·  문제 " + (currentQuestion + 1) + " / " + questionCount);
    }
}
