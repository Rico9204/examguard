package examguard.ui;

import examguard.suspicion.LiveScore;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Locale;

/** 좌석 하나의 점수 구성(총점·신호별 막대·근거 사건). 감독관 탭과 웹캠 탭이 같이 쓴다. 판정이 아니라 확인 순위용 값. */
final class ScoreView extends JPanel {
    // 점수 구간 색 (LiveScore.band와 같은 구간)
    static final Color OK = new Color(230, 233, 239), NOTE = new Color(255, 217, 138),
            REVIEW = new Color(255, 154, 77), FIRST = new Color(214, 52, 43);

    static Color bandColor(double v) {
        return v > 6 ? FIRST : v > 3 ? REVIEW : v > 0 ? NOTE : OK;
    }

    private final JLabel title = CbtStyle.label(" ", java.awt.Font.BOLD, 16, CbtStyle.NAVY);
    private final JLabel total = CbtStyle.label("-", java.awt.Font.BOLD, 30, CbtStyle.MUTED);
    private final JLabel band = CbtStyle.label(" ", java.awt.Font.BOLD, 15, CbtStyle.MUTED);
    private final Bars bars = new Bars();
    private final JTextArea events = new JTextArea(6, 30);
    /** 좁은 화면용: 구간 설명을 빼고 구간 이름만 쓰며, 근거 목록은 eventsPane()으로 받아 따로 놓는다 */
    private final boolean compact;
    private final JScrollPane eventsPane;

    ScoreView() {
        this(false);
    }

    ScoreView(boolean compact) {
        super(new BorderLayout(0, 8));
        this.compact = compact;
        setBackground(CbtStyle.PANEL);
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CbtStyle.LINE),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(title, BorderLayout.NORTH);
        JPanel t = new JPanel(new BorderLayout(10, 0));
        t.setOpaque(false);
        t.add(total, BorderLayout.WEST);
        t.add(band, BorderLayout.CENTER);
        top.add(t, BorderLayout.CENTER);
        events.setEditable(false);
        events.setFont(CbtStyle.font(java.awt.Font.PLAIN, 12));
        events.setForeground(CbtStyle.INK);
        JScrollPane sp = new JScrollPane(events);
        sp.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(CbtStyle.LINE), "근거 (최근 순)"));
        add(top, BorderLayout.NORTH);
        add(bars, BorderLayout.CENTER);
        eventsPane = sp;
        if (!compact) add(sp, BorderLayout.SOUTH);
        show(null, "좌석을 선택하세요");
    }

    /** 근거 목록. 좁은 화면(compact)에서 따로 배치할 때 쓴다 */
    JComponent eventsPane() {
        return eventsPane;
    }

    /** v가 null이면 비운다. */
    void show(LiveScore.View v, String header) {
        title.setText(header);
        if (v == null) {
            total.setText("-");
            total.setForeground(CbtStyle.MUTED);
            band.setText(" ");
            bars.parts = List.of();
            events.setText("");
        } else {
            total.setText(String.format(Locale.US, "%.1f", v.total()));
            Color c = bandColor(v.total());
            total.setForeground(CbtStyle.mix(c, Color.BLACK, 0.35));
            band.setText(compact ? v.band() : v.band() + "  (0 초과 주의 · 3 초과 확인 권장 · 6 초과 우선 확인)");
            bars.parts = v.parts();
            StringBuilder sb = new StringBuilder();
            for (LiveScore.Event e : v.events())
                sb.append(e.t()).append("  ").append(e.label()).append(e.d() > 0 ? String.format(Locale.US, "  (+%.1f)", e.d()) : "").append('\n');
            events.setText(sb.length() == 0 ? "눈에 띄는 사건 없음" : sb.toString());
            events.setCaretPosition(0);
        }
        bars.repaint();
    }

    /** 신호별 막대: 채움 = 점수/상한. 상한에 닿으면 빨강. */
    private static final class Bars extends JComponent {
        List<LiveScore.Part> parts = List.of();

        Bars() {
            setFont(CbtStyle.font(java.awt.Font.PLAIN, 12));
        }

        /** 막대 폭이 이보다 좁으면 이름 아래 줄에 막대를 그린다 */
        private static final int MIN_BAR = 60;
        private static final int ROWS = 6;

        private int labelWidth(FontMetrics fm) {
            int w = 0;
            for (LiveScore.Part p : parts) w = Math.max(w, fm.stringWidth(p.label()));
            return w == 0 ? fm.stringWidth("자리 이탈(얼굴·어깨 없음)") : w; // 아직 값이 없으면 가장 긴 이름 기준
        }

        private boolean stacked(int width) {
            FontMetrics fm = getFontMetrics(getFont());
            return width - (labelWidth(fm) + 10) - (fm.stringWidth("00.0/00") + 8) < MIN_BAR;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(300, stacked(getWidth() > 0 ? getWidth() : 300) ? ROWS * 36 + 4 : ROWS * 26 + 4);
        }

        @Override
        public void setBounds(int x, int y, int w, int h) {
            boolean before = stacked(getWidth());
            super.setBounds(x, y, w, h);
            if (before != stacked(w)) javax.swing.SwingUtilities.invokeLater(this::revalidate); // 줄 수가 바뀌면 높이를 다시 잰다
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(getFont());
            FontMetrics fm = g.getFontMetrics();
            // 글자 폭을 재서 막대에 남는 폭을 최대한 준다. 그래도 좁으면(나란히 보기) 이름 아래 줄에 막대를 그린다
            int valW = fm.stringWidth("00.0/00") + 8, barX = labelWidth(fm) + 10, barW = getWidth() - barX - valW;
            boolean stacked = stacked(getWidth());
            if (stacked) {
                barX = 0;
                barW = getWidth() - valW;
            }
            int y = 4;
            for (LiveScore.Part p : parts) {
                g.setColor(CbtStyle.INK);
                g.drawString(p.label(), 0, y + 14);
                int by = stacked ? y + 20 : y + 5;
                g.setColor(CbtStyle.LINE);
                g.fillRoundRect(barX, by, barW, 10, 6, 6);
                double f = Math.max(0, Math.min(1, p.value() / p.cap()));
                g.setColor(f >= 1 ? FIRST : CbtStyle.NAVY_LIGHT);
                g.fillRoundRect(barX, by, (int) Math.round(barW * f), 10, 6, 6);
                String val = String.format(Locale.US, "%.1f/%.0f", p.value(), p.cap());
                g.setColor(CbtStyle.MUTED);
                g.drawString(val, getWidth() - fm.stringWidth(val), by + 9);
                y += stacked ? 36 : 26;
            }
            g.dispose();
        }
    }
}
