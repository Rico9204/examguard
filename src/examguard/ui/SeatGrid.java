package examguard.ui;

import examguard.suspicion.LiveSeats;
import examguard.ui.cbt.CbtStyle;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * 시험장 좌석 격자 (5행 × 8열). 신호가 있는 좌석만 점수 색으로 칠한다.
 * 감독관 확인 탭과 나란히 보기 탭이 같이 쓴다.
 */
final class SeatGrid extends JComponent {
    private static final int ROWS = LiveSeats.ROOM_ROWS, COLS = LiveSeats.ROOM_COLS;

    private List<LiveSeats.View> views = List.of();
    private int selected = -1;
    /** 좌석 번호 옆에 붙일 짧은 글 (처리 기록 등). null이면 번호만 */
    private IntFunction<String> mark = i -> null;

    SeatGrid(int cellW, int cellH, IntConsumer onSelect) {
        setPreferredSize(new Dimension(COLS * cellW, ROWS * cellH));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int c = e.getX() * COLS / getWidth(), r = e.getY() * ROWS / getHeight();
                if (c < COLS && r < ROWS) onSelect.accept(r * COLS + c);
            }
        });
    }

    void setMark(IntFunction<String> mark) {
        this.mark = mark;
    }

    /** seat은 0부터 */
    void show(List<LiveSeats.View> views, int selected) {
        this.views = views;
        this.selected = selected;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth() / COLS, h = getHeight() / ROWS;
        Map<Integer, LiveSeats.View> by = new HashMap<>();
        for (LiveSeats.View v : views) by.put(v.seat(), v);
        for (int i = 0; i < ROWS * COLS; i++) {
            int x = (i % COLS) * w, y = (i / COLS) * h;
            LiveSeats.View v = by.get(i);
            g.setColor(v == null ? new Color(244, 246, 249) : ScoreView.bandColor(v.score().total()));
            g.fillRoundRect(x + 2, y + 2, w - 4, h - 4, 6, 6);
            g.setColor(i == selected ? CbtStyle.NAVY : v == null ? CbtStyle.LINE : CbtStyle.MUTED);
            g.setStroke(new BasicStroke(i == selected ? 3 : 1));
            g.drawRoundRect(x + 2, y + 2, w - 4, h - 4, 6, 6);
            g.setColor(CbtStyle.INK);
            // 좌석 번호는 항상 보이고, 실시간 좌석은 굵게 쓴다
            g.setFont(CbtStyle.font(v != null ? Font.BOLD : Font.PLAIN, 13));
            String m = mark.apply(i);
            String t = (i + 1) + (m == null ? "" : " " + m);
            g.drawString(t, x + (w - g.getFontMetrics().stringWidth(t)) / 2, y + h / 2 + 4);
        }
        g.dispose();
    }
}
