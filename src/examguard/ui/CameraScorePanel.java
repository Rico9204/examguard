package examguard.ui;

import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Insets;

/**
 * 웹캠 화면 + 점수 요약을 한 줄에, 근거 목록을 그 아래에 둔다.
 * 카메라 칸은 4:3 비율을 지켜서, 칸이 길쭉해져 위아래가 검게 비는 일이 없게 한다.
 * 웹캠 시연 탭과 나란히 보기 탭이 같이 쓴다.
 */
final class CameraScorePanel extends JPanel {
    /** 한 줄에서 카메라가 차지하는 폭 비율 */
    private static final double CAMERA_SHARE = 0.55;
    private static final int GAP = 8;

    final CameraView camera = new CameraView();
    final ScoreView score = new ScoreView(true);

    CameraScorePanel() {
        super(new BorderLayout(0, GAP));
        setOpaque(false);
        JPanel cameraBox = new JPanel(new BorderLayout());
        cameraBox.setBackground(CbtStyle.PANEL);
        cameraBox.setBorder(BorderFactory.createLineBorder(CbtStyle.LINE));
        cameraBox.add(camera, BorderLayout.CENTER);

        // 폭에 맞춰 카메라 4:3 높이를 정하고, 점수 요약은 남은 폭을 같은 높이로 쓴다
        JPanel row = new JPanel(null) {
            @Override
            public void doLayout() {
                int w = getWidth(), h = getHeight();
                int cw = (int) ((w - GAP) * CAMERA_SHARE);
                cameraBox.setBounds(0, 0, cw, h);
                score.setBounds(cw + GAP, 0, w - cw - GAP, h);
            }

            @Override
            public Dimension getPreferredSize() {
                int w = getParent() == null ? 600 : getParent().getWidth();
                if (w <= 0) w = 600;
                Insets in = cameraBox.getInsets();
                int cw = (int) ((w - GAP) * CAMERA_SHARE) - in.left - in.right;
                // 점수 요약(총점 + 막대 6개)이 잘리지 않는 높이는 확보한다
                return new Dimension(w, Math.max(cw * 3 / 4 + in.top + in.bottom, score.getPreferredSize().height));
            }
        };
        row.setOpaque(false);
        row.add(cameraBox);
        row.add(score);
        add(row, BorderLayout.NORTH);

        JComponent events = score.eventsPane();
        events.setPreferredSize(new Dimension(200, 120));
        add(events, BorderLayout.CENTER);
    }

    @Override
    public void setBounds(int x, int y, int w, int h) {
        boolean widthChanged = w != getWidth();
        super.setBounds(x, y, w, h);
        if (widthChanged) revalidate(); // 폭이 바뀌면 카메라 4:3 높이를 다시 잰다
    }
}
