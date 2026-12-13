package examguard.ui.cbt;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicGraphicsUtils;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;

/** CBT 화면 공통 색과 글꼴 */
public final class CbtStyle {
    public static final Color NAVY = new Color(26, 52, 92);
    public static final Color NAVY_LIGHT = new Color(46, 82, 132);
    public static final Color BACKGROUND = new Color(236, 240, 245);
    public static final Color PANEL = Color.WHITE;
    public static final Color LINE = new Color(196, 204, 214);
    public static final Color CURRENT_ROW = new Color(220, 232, 250);
    public static final Color INK = new Color(30, 30, 30);
    public static final Color MUTED = new Color(100, 110, 120);
    public static final Color WARNING = new Color(200, 40, 40);
    public static final Color SUBMIT = new Color(190, 50, 50);
    private static final Color DISABLED = new Color(205, 210, 218);

    private CbtStyle() {}

    public static Font font(int style, float size) {
        return new Font(Font.SANS_SERIF, style, Math.round(size));
    }

    public static JLabel label(String text, int style, float size, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font(style, size));
        l.setForeground(color);
        return l;
    }

    /**
     * 시스템 테마와 상관없이 같은 모양으로 보이는 평평한 버튼.
     * Windows 테마는 버튼 배경을 자체 스킨으로 그려 setBackground를 무시하므로(남색 버튼의 흰 글자가 안 보임)
     * 버튼 UI를 직접 지정한다. updateUI에서 지정해 두면 테마를 다시 적용해도 풀리지 않는다.
     */
    public static JButton button(String text, Color background, Color foreground) {
        JButton b = new JButton(text) {
            @Override
            public void updateUI() {
                setUI(new FlatButtonUI());
            }
        };
        b.setFont(font(Font.BOLD, 14));
        b.setBackground(background);
        b.setForeground(foreground);
        b.setOpaque(true);
        b.setContentAreaFilled(true);
        b.setBorderPainted(true);
        b.setFocusPainted(false);
        b.setRolloverEnabled(true);
        b.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(mix(background, Color.BLACK, 0.25)),
                BorderFactory.createEmptyBorder(8, 16, 8, 16)));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    /** a에서 b 쪽으로 t(0~1)만큼 섞은 색 */
    public static Color mix(Color a, Color b, double t) {
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** 배경을 상태(올림·누름·사용 불가)에 따라 직접 칠하는 버튼 UI */
    private static final class FlatButtonUI extends BasicButtonUI {
        @Override
        public void update(Graphics g, JComponent c) {
            AbstractButton b = (AbstractButton) c;
            if (b.isContentAreaFilled()) {
                g.setColor(stateBackground(b));
                g.fillRect(0, 0, c.getWidth(), c.getHeight());
            }
            paint(g, c);
        }

        private static Color stateBackground(AbstractButton b) {
            Color bg = b.getBackground();
            ButtonModel m = b.getModel();
            boolean dark = luminance(bg) < 0.5;
            if (!b.isEnabled()) return mix(bg, DISABLED, dark ? 0.7 : 0.4);
            if (m.isPressed() && m.isArmed()) return dark ? mix(bg, Color.BLACK, 0.25) : mix(bg, NAVY, 0.18);
            if (m.isRollover()) return dark ? mix(bg, Color.WHITE, 0.15) : mix(bg, NAVY, 0.08);
            return bg;
        }

        @Override
        protected void paintButtonPressed(Graphics g, AbstractButton b) {
            // 누른 색은 update에서 칠한다 (기본 구현은 테마의 회색으로 덮어씀)
        }

        @Override
        protected void paintText(Graphics g, AbstractButton b, Rectangle textRect, String text) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            FontMetrics fm = g2.getFontMetrics(b.getFont());
            Color fg = b.getForeground();
            if (!b.isEnabled()) fg = mix(fg, stateBackground(b), 0.45);
            g2.setColor(fg);
            BasicGraphicsUtils.drawStringUnderlineCharAt(b, g2, text, b.getDisplayedMnemonicIndex(),
                    textRect.x, textRect.y + fm.getAscent());
        }

        private static double luminance(Color c) {
            return (0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue()) / 255.0;
        }
    }
}
