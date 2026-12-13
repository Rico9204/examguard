package examguard.ui;

import examguard.suspicion.DemoServer;
import examguard.suspicion.LiveSeats;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.Window;
import java.io.IOException;
import java.util.List;

/**
 * 나란히 보기: 시험 창을 화면 왼쪽에 두고, 메인 창 오른쪽에 좌석 배치·웹캠 화면·점수를 한 번에 보여 준다.
 * 한 화면으로 시연할 때 시험 창과 감독 화면, 웹캠 창을 오가지 않아도 되게 하려는 것.
 * 시험 창을 여는 동안 웹캠 신호는 응시 중인 좌석으로 들어간다.
 */
final class SideBySideTab extends JPanel {
    /** 이 시간 안에 카메라 화면이 안 오면 카메라 창을 확인하라고 안내한다 */
    private static final long CAMERA_WAIT_MS = 8_000;

    private final JLabel head = CbtStyle.label("나란히 보기", Font.BOLD, 18, CbtStyle.NAVY);
    private final JLabel sub = CbtStyle.label(" ", Font.PLAIN, 12, CbtStyle.MUTED);
    private final SeatGrid grid = new SeatGrid(44, 34, this::select);
    private final CameraScorePanel live = new CameraScorePanel();
    private final CameraView camera = live.camera;
    private final ScoreView score = live.score;

    /** 응시 중인 좌석 (0부터, 없으면 -1) */
    private int examSeat = -1;
    private int selected = -1;
    private Window examWindow;
    private long startedAt;
    /** 카메라 화면이 처음 오면 시험 창과 이 창을 카메라 창 위로 올린다 */
    private boolean raisePending;
    private String cameraError;

    SideBySideTab() {
        super(new BorderLayout(0, 8));
        setBackground(CbtStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(head, BorderLayout.NORTH);
        north.add(sub, BorderLayout.CENTER);
        add(north, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(box("좌석 배치 (" + LiveSeats.ROOM_SEATS + "석)", grid), BorderLayout.NORTH);
        center.add(live, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        idle();
        new Timer(500, e -> tick()).start();
    }

    private static JPanel box(String title, JComponent body) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setBackground(CbtStyle.PANEL);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CbtStyle.LINE),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        p.add(CbtStyle.label(title, Font.BOLD, 13, CbtStyle.INK), BorderLayout.NORTH);
        p.add(body, BorderLayout.CENTER);
        return p;
    }

    /**
     * 시험 창이 열렸다. seat은 1부터. cameraBounds는 카메라 창을 띄울 자리(Swing 좌표).
     */
    void start(int seat, Window exam, Rectangle cameraBounds) {
        examSeat = seat - 1;
        selected = examSeat;
        examWindow = exam;
        startedAt = System.currentTimeMillis();
        cameraError = null;
        head.setText(seat + "번 좌석 응시 중");
        sub.setText("웹캠과 응시 앱의 신호가 " + seat + "번 좌석 점수에 함께 쌓입니다.");
        DemoServer.seats().linkWebcam(examSeat, startedAt);
        try {
            raisePending = !CameraBrowser.isOpen();
            CameraBrowser.open(cameraBounds);
        } catch (IOException | UnsupportedOperationException e) {
            raisePending = false;
            cameraError = "카메라 창을 열지 못했습니다. 브라우저에서 " + CameraBrowser.URL + " 를 직접 여세요.";
        }
        tick();
    }

    /** 시험 창이 닫혔다. 카메라 창도 닫아 카메라를 끈다. */
    void stop() {
        CameraBrowser.close();
        examSeat = -1;
        examWindow = null;
        raisePending = false;
        idle();
    }

    private void idle() {
        head.setText("나란히 보기");
        sub.setText("① 응시 시작에서 [나란히 보기]를 켜고 시험 창을 열면, 화면을 나눠 시험 창과 이 화면을 함께 띄웁니다.");
        camera.setWaiting("시험 창을 열면 카메라가 켜집니다");
    }

    private void select(int seat) {
        selected = seat;
        tick();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        if (examSeat >= 0) {
            DemoServer.seats().linkWebcam(examSeat, now);
            if (cameraError != null) camera.setWaiting(cameraError);
            else if (now - startedAt < CAMERA_WAIT_MS) camera.setWaiting("카메라를 켜는 중입니다");
            else camera.setWaiting("카메라 화면이 오지 않습니다. 카메라 창에서 카메라 사용을 허용했는지, 인터넷이 연결됐는지 확인하세요.");
            if (raisePending && camera.live()) {
                raisePending = false;
                raise();
            }
        }
        List<LiveSeats.View> views = DemoServer.seats().views(now);
        grid.show(views, selected);
        LiveSeats.View sel = views.stream().filter(v -> v.seat() == selected).findFirst().orElse(null);
        if (sel == null) {
            score.show(null, selected < 0 ? "좌석을 누르면 점수가 나옵니다" : (selected + 1) + "번 좌석: 신호 없음");
        } else {
            String st = sel.submitted() ? " · 답안 제출" : sel.exam() && sel.minute() >= 0 ? " · " + sel.minute() + "분째" : "";
            score.show(sel.score(), (sel.seat() + 1) + "번 좌석" + st);
        }
    }

    /**
     * 카메라 창이 처음 뜨면 맨 위에 와서 이 화면을 가린다. 카메라가 켜진 것을 확인한 뒤 시험 창과 이 창을 다시 위로 올린다.
     * (카메라 허용을 물어야 할 때는 카메라 창이 보여야 하므로 화면이 오기 전까지는 그대로 둔다)
     */
    private void raise() {
        Window main = SwingUtilities.getWindowAncestor(this);
        for (Window w : new Window[]{main, examWindow}) {
            if (w == null || !w.isShowing()) continue;
            w.setAlwaysOnTop(true); // Windows는 다른 프로그램이 앞에 있으면 toFront만으로는 올라오지 않는다
            w.setAlwaysOnTop(false);
            w.toFront();
        }
    }
}
