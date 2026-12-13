package examguard.ui;

import examguard.suspicion.DemoServer;
import examguard.suspicion.LiveSeats;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

/**
 * 감독관 확인 화면 (예전 dashboard.html의 실시간 부분). 웹캠 신호와 응시 클라이언트 신호를 합친 "확인 우선순위"를 좌석별로 보여 준다.
 * 자동으로 판정하지 않는다. 버튼은 감독관의 처리 기록만 남긴다(메모리에만 저장).
 * 시험장 한 곳(5행 × 8열 = 40석, 응시자 번호 = 좌석 번호)을 가정한다.
 * shortcut: 합성 데이터 300명·경과 슬라이더·유출 사진 추적은 옮기지 않았다 — 필요하면 dashboard.html을 그대로 쓴다.
 */
final class SupervisorTab extends JPanel {
    private static final int ROWS = LiveSeats.ROOM_ROWS, COLS = LiveSeats.ROOM_COLS;
    private static final Map<String, String> ACTIONS = Map.of("confirm", "현장 확인", "clear", "이상 없음", "keep", "증거 보존");

    private final SeatMap map = new SeatMap();
    private final DefaultTableModel model = new DefaultTableModel(new String[]{"좌석", "점수", "상태", "출처", "처리"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final ScoreView detail = new ScoreView();
    private final JLabel count = CbtStyle.label(" ", Font.PLAIN, 13, CbtStyle.MUTED);
    private final Map<Integer, String> done = new HashMap<>();
    private List<LiveSeats.View> views = List.of();
    private int selected = -1;

    SupervisorTab() {
        super(new BorderLayout(0, 8));
        setBackground(CbtStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JLabel head = CbtStyle.label("감독관 확인 화면", Font.BOLD, 20, CbtStyle.NAVY);
        JLabel sub = CbtStyle.label("웹캠 신호 · 응시 앱 신호를 합친 \"확인 우선순위\"입니다. 자동으로 부정행위를 판정하지 않으며 최종 판단은 감독관이 합니다. 점수는 확률이 아니라 가정값 기반 로그우도비(LLR)입니다.",
                Font.PLAIN, 12, CbtStyle.MUTED);
        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(head, BorderLayout.NORTH);
        north.add(sub, BorderLayout.CENTER);
        north.add(count, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);

        JPanel mapBox = new JPanel(new BorderLayout(0, 6));
        mapBox.setBackground(CbtStyle.PANEL);
        mapBox.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CbtStyle.LINE), BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        mapBox.add(CbtStyle.label("시험장 좌석 배치 (" + ROWS + "행 × " + COLS + "열, " + LiveSeats.ROOM_SEATS + "석) · 색 = 점수 구간, 회색 = 신호 없음", Font.BOLD, 13, CbtStyle.INK), BorderLayout.NORTH);
        mapBox.add(map, BorderLayout.CENTER);
        mapBox.add(legend(), BorderLayout.SOUTH);

        table.setFont(CbtStyle.font(Font.PLAIN, 13));
        table.setRowHeight(24);
        table.getTableHeader().setFont(CbtStyle.font(Font.BOLD, 13));
        table.setSelectionBackground(CbtStyle.CURRENT_ROW);
        table.setSelectionForeground(CbtStyle.INK);
        table.getSelectionModel().addListSelectionListener(e -> {
            int r = table.getSelectedRow();
            if (!e.getValueIsAdjusting() && r >= 0 && r < views.size()) select(views.get(r).seat()); // 표 행 순서 = views 순서
        });
        JScrollPane rankScroll = new JScrollPane(table);
        rankScroll.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(CbtStyle.LINE), "확인 우선순위 (점수 높은 순)"));
        rankScroll.setPreferredSize(new Dimension(420, 200));

        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.setOpaque(false);
        left.add(mapBox, BorderLayout.CENTER);
        left.add(rankScroll, BorderLayout.SOUTH);

        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.setOpaque(false);
        right.add(detail, BorderLayout.CENTER);
        right.add(actions(), BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(0.6);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);

        new Timer(1000, e -> refresh()).start();
        refresh();
    }

    private JPanel legend() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        p.setOpaque(false);
        String[] names = {"정상 범위", "주의 (LLR>0)", "확인 권장 (>3)", "우선 확인 (>6)"};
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

    private void mark(String action) {
        if (selected < 0) return;
        if (action == null) done.remove(selected);
        else done.put(selected, action);
        refresh();
    }

    private void select(int seat) {
        if (seat == selected) return;
        selected = seat;
        refresh();
    }

    private void refresh() {
        views = new ArrayList<>(DemoServer.seats().views(System.currentTimeMillis()));
        views.sort(Comparator.comparingDouble((LiveSeats.View v) -> v.score().total()).reversed());
        count.setText(views.isEmpty() ? "실시간 좌석 없음 — 웹캠 탭에서 좌석을 정하거나 응시 앱을 시작하세요" : "실시간 좌석 " + views.size() + "개");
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
        map.repaint();
        LiveSeats.View sel = views.stream().filter(v -> v.seat() == selected).findFirst().orElse(null);
        if (sel == null) {
            detail.show(null, selected < 0 ? "좌석이나 순위 행을 눌러 근거를 확인하세요" : (selected + 1) + "번 좌석 — 신호 없음");
        } else {
            String st = sel.submitted() ? "답안 제출 완료" : sel.exam() && sel.minute() >= 0 ? "응시 중 " + sel.minute() + "분" : "";
            detail.show(sel.score(), (sel.seat() + 1) + "번 좌석 · " + (st.isEmpty() ? "" : st + " · ") + (sel.ageSec() > 3 ? "마지막 수신 " + sel.ageSec() + "초 전" : "수신 중"));
        }
    }

    /** 시험장 좌석 격자. 신호가 있는 좌석만 점수 색으로 칠한다. */
    private final class SeatMap extends JComponent {
        SeatMap() {
            setPreferredSize(new Dimension(COLS * 64, ROWS * 48));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    int c = e.getX() * COLS / getWidth(), r = e.getY() * ROWS / getHeight();
                    if (c < COLS && r < ROWS) select(r * COLS + c);
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(CbtStyle.font(Font.PLAIN, 13));
            int w = getWidth() / COLS, h = getHeight() / ROWS;
            Map<Integer, LiveSeats.View> by = new HashMap<>();
            for (LiveSeats.View v : views) by.put(v.seat(), v);
            for (int i = 0; i < ROWS * COLS; i++) {
                int x = (i % COLS) * w, y = (i / COLS) * h;
                LiveSeats.View v = by.get(i);
                g.setColor(v == null ? new Color(244, 246, 249) : ScoreView.bandColor(v.score().total()));
                g.fillRoundRect(x + 2, y + 2, w - 4, h - 4, 6, 6);
                g.setColor(i == selected ? CbtStyle.NAVY : v == null ? CbtStyle.LINE : CbtStyle.MUTED);
                g.setStroke(new java.awt.BasicStroke(i == selected ? 3 : 1));
                g.drawRoundRect(x + 2, y + 2, w - 4, h - 4, 6, 6);
                g.setColor(CbtStyle.INK);
                // 좌석 번호는 항상 보이고, 실시간 좌석은 굵게, 처리한 좌석은 처리 이름 첫 글자를 덧붙인다
                g.setFont(CbtStyle.font(v != null ? Font.BOLD : Font.PLAIN, 13));
                String t = (i + 1) + (done.containsKey(i) ? " " + ACTIONS.get(done.get(i)).substring(0, 1) : "");
                g.drawString(t, x + (w - g.getFontMetrics().stringWidth(t)) / 2, y + h / 2 + 4);
            }
            g.dispose();
        }
    }
}
