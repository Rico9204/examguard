package examguard.ui;

import examguard.suspicion.DemoServer;
import examguard.suspicion.LiveScore;
import examguard.suspicion.LiveSeats;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.EnumSet;

/**
 * 웹캠 시연 화면. 점수·좌석·수동 신호는 여기서 다루고, 카메라 영상 인식(고개·손·자리·얼굴 수)은
 * 브라우저의 MediaPipe가 하므로 [카메라 감지 페이지 열기]로 따로 켠다 (Java에는 같은 인식기가 없다).
 * 브라우저가 인식 표시를 그린 화면을 서버로 보내면 이 탭의 CameraView가 띄운다.
 * shortcut: 실제 BLE 대상 선택(ble_scan.py)과 집계 창 길이 선택은 옮기지 않았다 — 필요하면 웹캠 페이지를 그대로 쓴다.
 */
final class WebcamTab extends JPanel {
    private final JSpinner seat = new JSpinner(new SpinnerNumberModel(5, 1, LiveSeats.ROOM_SEATS, 1));
    private final JLabel info = CbtStyle.label(" ", Font.PLAIN, 12, CbtStyle.MUTED);
    private final JLabel status = CbtStyle.label(" ", Font.PLAIN, 12, CbtStyle.MUTED);
    private final CameraScorePanel live = new CameraScorePanel();
    private final ScoreView score = live.score;
    private final CameraView camera = live.camera;
    private final boolean serverUp;

    WebcamTab(boolean serverUp) {
        super(new BorderLayout(12, 0));
        this.serverUp = serverUp;
        setBackground(CbtStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setOpaque(false);
        side.add(left(CbtStyle.label("웹캠 시연", Font.BOLD, 20, CbtStyle.NAVY)));
        side.add(left(CbtStyle.label("<html>고른 좌석의 웹캠 신호와 점수를 보여 줍니다.</html>", Font.PLAIN, 12, CbtStyle.MUTED)));
        side.add(Box.createVerticalStrut(12));

        JPanel seatRow = new JPanel(new BorderLayout(8, 0));
        seatRow.setOpaque(false);
        seatRow.add(CbtStyle.label("좌석 번호", Font.PLAIN, 13, CbtStyle.INK), BorderLayout.WEST);
        seatRow.add(seat, BorderLayout.CENTER);
        side.add(left(seatRow));
        side.add(left(info));
        side.add(Box.createVerticalStrut(12));

        side.add(left(CbtStyle.label("카메라 없이 신호 넣어 보기", Font.BOLD, 12, CbtStyle.INK)));
        JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
        grid.setOpaque(false);
        for (LiveScore.Signal s : new LiveScore.Signal[]{LiveScore.Signal.GAZE, LiveScore.Signal.TOUCH, LiveScore.Signal.SEAT, LiveScore.Signal.MULTI, LiveScore.Signal.BLE}) {
            JButton b = CbtStyle.button(s.name().equals("BLE") ? "BLE 글래스 광고" : manualLabel(s), CbtStyle.NAVY, Color.WHITE);
            b.setFont(CbtStyle.font(Font.BOLD, 12));
            b.addActionListener(e -> press(s));
            grid.add(b);
        }
        JButton reset = CbtStyle.button("점수 초기화", CbtStyle.PANEL, CbtStyle.INK);
        reset.setFont(CbtStyle.font(Font.BOLD, 12));
        reset.addActionListener(e -> {
            link();
            DemoServer.seats().webcamScore().reset();
            refresh();
        });
        grid.add(reset);
        side.add(left(grid));
        side.add(Box.createVerticalStrut(12));

        JButton cam = CbtStyle.button("카메라 감지 페이지 열기", CbtStyle.NAVY_LIGHT, Color.WHITE);
        cam.setFont(CbtStyle.font(Font.BOLD, 12));
        cam.addActionListener(e -> openCamera());
        side.add(left(cam));
        side.add(left(CbtStyle.label("<html>영상은 브라우저 안에서만 처리하고 밖으로 보내지 않습니다. 인식 결과만 이 좌석 점수에 반영됩니다. 처음 한 번은 인식 모델을 내려받아야 해서 인터넷이 필요합니다.</html>",
                Font.PLAIN, 12, CbtStyle.MUTED)));
        side.add(Box.createVerticalStrut(8));
        side.add(left(status));

        add(side, BorderLayout.WEST);
        camera.setWaiting("[카메라 감지 페이지 열기]를 누르면 카메라 화면이 여기에 나옵니다");
        add(live, BorderLayout.CENTER);

        new Timer(500, e -> refresh()).start();
        refresh();
    }

    private static String manualLabel(LiveScore.Signal s) {
        return switch (s) {
            case GAZE -> "고개 이탈 발생";
            case TOUCH -> "손-얼굴 접촉 발생";
            case SEAT -> "자리 이탈 발생";
            default -> "얼굴 2개 발생";
        };
    }

    private static <T extends Component> T left(T c) {
        ((javax.swing.JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    private int seatIdx() {
        return (Integer) seat.getValue() - 1;
    }

    /** 웹캠 신호가 들어갈 좌석을 알린다 (감독관 화면이 이 좌석을 "웹캠 연결됨"으로 표시). */
    private void link() {
        DemoServer.seats().linkWebcam(seatIdx(), System.currentTimeMillis());
    }

    private void press(LiveScore.Signal s) {
        link();
        DemoServer.seats().webcamScore().window(EnumSet.of(s));
        refresh();
    }

    private void openCamera() {
        try {
            CameraBrowser.open(null);
        } catch (Exception e) {
            status.setText("브라우저를 열지 못했습니다. 주소창에 " + CameraBrowser.URL + " 를 직접 입력하세요.");
        }
    }

    private void refresh() {
        if (isShowing()) link(); // 이 탭을 보는 동안만 좌석을 웹캠에 연결해 둔다
        int n = (Integer) seat.getValue();
        info.setText(n + "번 좌석 (" + ((n - 1) / LiveSeats.ROOM_COLS + 1) + "행 " + ((n - 1) % LiveSeats.ROOM_COLS + 1) + "열)에 연결됨");
        status.setText(serverUp ? " " : "점수 서버를 켜지 못했습니다. 다른 프로그램이 8787 포트를 쓰고 있을 수 있습니다. 카메라 감지 페이지와 응시 앱 연동을 쓸 수 없습니다.");
        score.show(DemoServer.seats().webcamScore().view(12), n + "번 좌석 웹캠 점수");
    }
}
