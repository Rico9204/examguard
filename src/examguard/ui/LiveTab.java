package examguard.ui;

import examguard.suspicion.DemoServer;
import examguard.suspicion.LiveScore;
import examguard.suspicion.LiveSeats;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 감독관 화면 [실시간 감독]: 좌석 배치, 확인 순서, 고른 좌석의 웹캠 화면·점수·근거, 처리 기록, 웹캠 설정을 한 화면에 둔다.
 * (예전 ③ 감독관 확인 · ④ 웹캠 시연 · ⑤ 나란히 보기를 합친 것)
 * 창이 넓으면 왼쪽 좌석·순서 / 오른쪽 웹캠·점수, 나란히 보기처럼 좁으면 위에서 아래로 쌓는다.
 * 자동으로 판정하지 않는다. 처리 버튼은 감독관의 기록만 남긴다(메모리에만 저장).
 */
final class LiveTab extends JPanel {
    private static final int COLS = LiveSeats.ROOM_COLS;
    /** 이보다 좁으면 세로로 쌓는다 (나란히 보기에서 화면의 40%) */
    private static final int NARROW = 900;
    /** 이 시간 안에 카메라 화면이 안 오면 카메라 창을 확인하라고 안내한다 */
    private static final long CAMERA_WAIT_MS = 8_000;
    private static final Map<String, String> ACTIONS = Map.of("confirm", "현장 확인", "clear", "이상 없음", "keep", "증거 보존");

    private final boolean serverUp;
    private final JLabel head = CbtStyle.label("실시간 감독", Font.BOLD, 20, CbtStyle.NAVY);
    private final JLabel sub = CbtStyle.label(" ", Font.PLAIN, 12, CbtStyle.MUTED);
    private final SeatGrid grid = new SeatGrid(64, 46, this::select);
    private final DefaultTableModel model = new DefaultTableModel(new String[]{"좌석", "점수", "상태", "출처", "처리"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final CameraScorePanel live = new CameraScorePanel();
    private final JPanel gridBox, tableBox, actionsRow, camBox;
    private final JSpinner camSeat = new JSpinner(new SpinnerNumberModel(1, 1, LiveSeats.ROOM_SEATS, 1));
    private final JLabel camStatus = CbtStyle.label(" ", Font.PLAIN, 12, CbtStyle.MUTED);
    private final Map<Integer, String> done = new HashMap<>();

    private List<LiveSeats.View> views = List.of();
    private int selected = -1;
    private Boolean narrow;
    /** 응시 중인 좌석 (0부터, 없으면 -1). 이 동안 웹캠은 이 좌석으로 간다 */
    private int examSeat = -1;
    private Window examWindow;
    private long cameraOpenedAt;
    /** 카메라 화면이 처음 오면 시험 창과 이 창을 카메라 창 위로 올린다 */
    private boolean raisePending;
    private String cameraError;
    /** 표를 다시 채우는 중 (이때 생기는 선택 변경은 사용자가 고른 것이 아니다) */
    private boolean filling;

    /** 감독 서버(8787)를 켜지 못했을 때 안내. 실시간 감독 신호와 카메라 화면이 들어오지 않는다 */
    static final String SERVER_DOWN = "감독 서버를 켜지 못했습니다. 이미 켜 둔 프로그램 창이 있으면 모두 닫고, examguard 폴더에서 run.bat으로 다시 실행하세요.";

    LiveTab(boolean serverUp) {
        super(new BorderLayout(0, 8));
        this.serverUp = serverUp;
        setBackground(CbtStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(head, BorderLayout.NORTH);
        north.add(sub, BorderLayout.CENTER);
        if (!serverUp) { // 접힌 [웹캠 설정] 안 문구만으로는 안 보이므로 맨 위에 크게 알린다
            JLabel down = CbtStyle.label("<html>⚠ " + SERVER_DOWN + "</html>", Font.BOLD, 14, Color.WHITE);
            down.setOpaque(true);
            down.setBackground(CbtStyle.WARNING);
            down.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
            north.add(down, BorderLayout.SOUTH);
        }
        add(north, BorderLayout.NORTH);

        gridBox = box("좌석 배치 (" + LiveSeats.ROOM_SEATS + "석) · 흰 칸은 신호 없음", grid);
        gridBox.add(legend(), BorderLayout.SOUTH);
        grid.setMark(i -> done.containsKey(i) ? ACTIONS.get(done.get(i)).substring(0, 1) : null); // 처리한 좌석은 처리 이름 첫 글자

        table.setFont(CbtStyle.font(Font.PLAIN, 13));
        table.setRowHeight(24);
        table.getTableHeader().setFont(CbtStyle.font(Font.BOLD, 13));
        table.setSelectionBackground(CbtStyle.CURRENT_ROW);
        table.setSelectionForeground(CbtStyle.INK);
        table.getSelectionModel().addListSelectionListener(e -> {
            int r = table.getSelectedRow();
            if (!filling && !e.getValueIsAdjusting() && r >= 0 && r < views.size()) select(views.get(r).seat()); // 표 행 순서 = views 순서
        });
        JScrollPane ts = new JScrollPane(table);
        ts.setBorder(BorderFactory.createEmptyBorder());
        tableBox = box("확인 순서 (점수 높은 순)", ts);
        tableBox.setPreferredSize(new Dimension(420, 180));

        actionsRow = actions();
        camBox = cameraControls();

        live.camera.setWaiting("[카메라 켜기]를 누르면 카메라 화면이 여기에 나옵니다");
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                arrange();
            }
        });
        arrange();
        new Timer(500, e -> tick()).start();
        tick();
    }

    // ── 배치

    /** 폭에 따라 넓은 배치(좌우) / 좁은 배치(위아래)로 다시 놓는다 */
    private void arrange() {
        boolean n = getWidth() > 0 && getWidth() < NARROW;
        if (narrow != null && narrow == n) return;
        narrow = n;
        BorderLayout bl = (BorderLayout) getLayout();
        java.awt.Component old = bl.getLayoutComponent(BorderLayout.CENTER);
        if (old != null) remove(old);

        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.setOpaque(false);
        right.add(live, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(0, 6));
        bottom.setOpaque(false);
        bottom.add(camBox, BorderLayout.NORTH);
        bottom.add(actionsRow, BorderLayout.SOUTH);
        right.add(bottom, BorderLayout.SOUTH);

        JPanel center = new JPanel(new BorderLayout(10, 8));
        center.setOpaque(false);
        if (n) {
            // 좁을 때: 좌석 배치 → 웹캠·점수 → 처리 (확인 순서 표는 좌석 색으로 대신한다)
            center.add(gridBox, BorderLayout.NORTH);
            center.add(right, BorderLayout.CENTER);
        } else {
            JPanel left = new JPanel(new BorderLayout(0, 8));
            left.setOpaque(false);
            left.add(gridBox, BorderLayout.NORTH);
            left.add(tableBox, BorderLayout.CENTER);
            JPanel cols = new JPanel(new GridLayout(1, 2, 12, 0));
            cols.setOpaque(false);
            cols.add(left);
            cols.add(right);
            center.add(cols, BorderLayout.CENTER);
        }
        add(center, BorderLayout.CENTER);
        revalidate();
        repaint();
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

    private JPanel legend() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        p.setOpaque(false);
        String[] names = {"정상 범위", "주의", "확인 권장", "우선 확인"};
        Color[] cols = {ScoreView.OK, ScoreView.NOTE, ScoreView.REVIEW, ScoreView.FIRST};
        for (int i = 0; i < names.length; i++) {
            JLabel l = CbtStyle.label(names[i], Font.PLAIN, 12, CbtStyle.MUTED);
            final Color c = cols[i];
            l.setIcon(new javax.swing.Icon() {
                public void paintIcon(java.awt.Component k, Graphics g, int x, int y) {
                    g.setColor(c);
                    g.fillRect(x, y, 12, 12);
                }
                public int getIconWidth() { return 12; }
                public int getIconHeight() { return 12; }
            });
            p.add(l);
        }
        return p;
    }

    private JPanel actions() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        p.setOpaque(false);
        for (Map.Entry<String, String> a : new java.util.TreeMap<>(ACTIONS).entrySet()) {
            JButton b = CbtStyle.button(a.getValue(), CbtStyle.NAVY, Color.WHITE);
            b.setFont(CbtStyle.font(Font.BOLD, 13));
            b.addActionListener(e -> mark(a.getKey()));
            p.add(b);
        }
        JButton undo = CbtStyle.button("처리 취소", CbtStyle.PANEL, CbtStyle.INK);
        undo.setFont(CbtStyle.font(Font.BOLD, 13));
        undo.addActionListener(e -> mark(null));
        p.add(undo);
        return p;
    }

    /** 웹캠 설정 (접어 둠): 웹캠 좌석, 카메라 켜기·끄기, 카메라 없이 신호 넣기, 점수 초기화 */
    private JPanel cameraControls() {
        JPanel body = new JPanel(new BorderLayout(0, 6));
        body.setOpaque(false);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row.setOpaque(false);
        row.add(CbtStyle.label("웹캠 좌석", Font.PLAIN, 13, CbtStyle.INK));
        row.add(camSeat);
        JButton on = small("카메라 켜기", CbtStyle.NAVY_LIGHT, Color.WHITE);
        on.addActionListener(e -> openCamera(null));
        JButton off = small("카메라 끄기", CbtStyle.PANEL, CbtStyle.INK);
        off.addActionListener(e -> CameraBrowser.close());
        row.add(on);
        row.add(off);
        body.add(row, BorderLayout.NORTH);

        JPanel manual = new JPanel(new GridLayout(0, 3, 6, 6));
        manual.setOpaque(false);
        for (LiveScore.Signal s : new LiveScore.Signal[]{LiveScore.Signal.GAZE, LiveScore.Signal.TOUCH, LiveScore.Signal.SEAT,
                LiveScore.Signal.MULTI, LiveScore.Signal.BLE}) {
            JButton b = small(manualLabel(s), CbtStyle.NAVY, Color.WHITE);
            b.addActionListener(e -> press(s));
            manual.add(b);
        }
        JButton reset = small("점수 초기화", CbtStyle.PANEL, CbtStyle.INK);
        reset.addActionListener(e -> {
            linkCamera(System.currentTimeMillis());
            DemoServer.seats().webcamScore().reset();
            tick();
        });
        manual.add(reset);
        JPanel m = new JPanel(new BorderLayout(0, 4));
        m.setOpaque(false);
        m.add(CbtStyle.label("카메라 없이 신호 넣어 보기 (웹캠 좌석에 들어감)", Font.PLAIN, 12, CbtStyle.MUTED), BorderLayout.NORTH);
        m.add(manual, BorderLayout.CENTER);
        body.add(m, BorderLayout.CENTER);
        body.add(camStatus, BorderLayout.SOUTH);
        body.setVisible(false);

        JToggleButton toggle = new JToggleButton("웹캠 설정 ▼");
        toggle.setFont(CbtStyle.font(Font.PLAIN, 12));
        toggle.setFocusable(false);
        toggle.addActionListener(e -> {
            body.setVisible(toggle.isSelected());
            toggle.setText(toggle.isSelected() ? "웹캠 설정 ▲" : "웹캠 설정 ▼");
            revalidate();
        });
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        JPanel t = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        t.setOpaque(false);
        t.add(toggle);
        p.add(t, BorderLayout.NORTH);
        p.add(body, BorderLayout.CENTER);
        return p;
    }

    private static JButton small(String text, Color bg, Color fg) {
        JButton b = CbtStyle.button(text, bg, fg);
        b.setFont(CbtStyle.font(Font.BOLD, 12));
        return b;
    }

    private static String manualLabel(LiveScore.Signal s) {
        return switch (s) {
            case GAZE -> "고개 이탈";
            case TOUCH -> "손-얼굴 접촉";
            case SEAT -> "자리 이탈";
            case MULTI -> "얼굴 2개";
            default -> "BLE 글래스";
        };
    }

    // ── 시험과 카메라

    /**
     * 나란히 보기로 시험 창이 열렸다. seat은 1부터. cameraBounds는 카메라 창을 띄울 자리(Swing 좌표).
     * 웹캠을 이 좌석에 연결하고 카메라 창을 연다.
     */
    void examStarted(int seat, Window exam, Rectangle cameraBounds) {
        examSeat = seat - 1;
        examWindow = exam;
        camSeat.setValue(seat);
        selected = examSeat;
        head.setText(seat + "번 좌석 응시 중");
        sub.setText("웹캠과 응시 앱의 신호가 " + seat + "번 좌석 점수에 함께 쌓입니다.");
        raisePending = !CameraBrowser.isOpen();
        openCamera(cameraBounds);
    }

    /** 시험 창이 닫혔다. 카메라 창도 닫아 카메라를 끈다. */
    void examEnded() {
        CameraBrowser.close();
        examSeat = -1;
        examWindow = null;
        raisePending = false;
        tick();
    }

    private void openCamera(Rectangle bounds) {
        cameraOpenedAt = System.currentTimeMillis();
        cameraError = null;
        linkCamera(cameraOpenedAt);
        try {
            CameraBrowser.open(bounds);
        } catch (IOException | UnsupportedOperationException e) {
            raisePending = false;
            cameraError = "카메라 창을 열지 못했습니다. 브라우저에서 " + CameraBrowser.URL + " 를 직접 여세요.";
        }
        tick();
    }

    /** 웹캠 신호가 들어갈 좌석을 알린다 */
    private void linkCamera(long now) {
        DemoServer.seats().linkWebcam((Integer) camSeat.getValue() - 1, now);
    }

    private void press(LiveScore.Signal s) {
        linkCamera(System.currentTimeMillis());
        DemoServer.seats().webcamScore().window(EnumSet.of(s));
        select((Integer) camSeat.getValue() - 1);
    }

    // ── 화면 갱신

    private void mark(String action) {
        if (selected < 0) return;
        if (action == null) done.remove(selected);
        else done.put(selected, action);
        tick();
    }

    private void select(int seat) {
        selected = seat;
        tick();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        boolean cameraLive = CameraBrowser.isOpen() || now - DemoServer.frameAt() < 3_000;
        if (cameraLive) linkCamera(now); // 카메라가 켜져 있는 동안만 웹캠 좌석을 연결해 둔다
        if (examSeat < 0) {
            head.setText("실시간 감독");
            sub.setText("웹캠과 응시 앱에서 들어온 신호로 먼저 확인할 좌석을 정렬합니다. 부정행위 여부는 감독관이 직접 확인해 판단합니다.");
        }
        cameraText(now);
        if (raisePending && live.camera.live()) {
            raisePending = false;
            raise();
        }
        camStatus.setText(serverUp ? " " : SERVER_DOWN);

        views = new ArrayList<>(DemoServer.seats().views(now));
        views.sort(Comparator.comparingDouble((LiveSeats.View v) -> v.score().total()).reversed());
        filling = true;
        model.setRowCount(0);
        int keepRow = -1;
        for (int i = 0; i < views.size(); i++) {
            LiveSeats.View v = views.get(i);
            String src = (v.webcam() ? "웹캠" : "") + (v.webcam() && v.exam() ? " + " : "") + (v.exam() ? "응시 앱" : "");
            model.addRow(new Object[]{(v.seat() + 1) + "번 (" + (v.seat() / COLS + 1) + "행 " + (v.seat() % COLS + 1) + "열)",
                    String.format(Locale.US, "%.1f", v.score().total()), v.score().band(), src.isEmpty() ? "연결 끊김" : src,
                    done.containsKey(v.seat()) ? ACTIONS.get(done.get(v.seat())) : ""});
            if (v.seat() == selected) keepRow = i;
        }
        if (keepRow >= 0) table.getSelectionModel().setSelectionInterval(keepRow, keepRow);
        filling = false;
        grid.show(views, selected);

        LiveSeats.View sel = views.stream().filter(v -> v.seat() == selected).findFirst().orElse(null);
        if (sel == null) {
            live.score.show(null, selected < 0
                    ? (views.isEmpty() ? "연결된 좌석이 없습니다" : "좌석을 누르면 점수와 근거가 나옵니다")
                    : (selected + 1) + "번 좌석: 신호 없음");
        } else {
            String st = sel.submitted() ? " · 답안 제출" : sel.exam() && sel.minute() >= 0 ? " · " + sel.minute() + "분째" : "";
            live.score.show(sel.score(), (sel.seat() + 1) + "번 좌석" + st);
        }
    }

    private void cameraText(long now) {
        if (cameraError != null) live.camera.setWaiting(cameraError);
        else if (!CameraBrowser.isOpen()) live.camera.setWaiting("[웹캠 설정 ▼] → [카메라 켜기]를 누르면 카메라 화면이 여기에 나옵니다");
        else if (now - cameraOpenedAt < CAMERA_WAIT_MS) live.camera.setWaiting("카메라를 켜는 중입니다");
        else live.camera.setWaiting("카메라 화면이 오지 않습니다. 카메라 창에서 카메라 사용을 허용했는지, 인터넷이 연결됐는지 확인하세요.");
    }

    /**
     * 카메라 창이 처음 뜨면 맨 위에 와서 이 화면을 가린다. 카메라가 켜진 것을 확인한 뒤 이 창과 시험 창을 다시 위로 올린다.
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
