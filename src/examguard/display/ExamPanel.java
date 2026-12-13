package examguard.display;

import examguard.model.QuestionVariant;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/** 시험 문제를 보호 레이어를 통해 그리고, 마우스·방향키 위치에 맞춰 보이는 곳을 옮긴다. */
public class ExamPanel extends JPanel {
    public static final int CONTENT_WIDTH = 760;
    /** 문제 글자 크기 (100%일 때) */
    private static final int FONT_SIZE = 20;
    private static final int KEY_STEP = 16;

    private ProtectionLayer layer = new ZeroInfoSpotlightLayer();
    private QuestionVariant current;
    private int questionIndex;
    private BufferedImage sharp;
    private Point focus;
    private int radius = 90;
    private int contentWidth = CONTENT_WIDTH;
    private double fontScale = 1.0;
    private boolean keyboardEnabled;
    private Watermark watermark;

    public ExamPanel() {
        setBackground(Color.WHITE);
        setFocusable(true);
        setPreferredSize(new Dimension(CONTENT_WIDTH, QuestionRenderer.MIN_HEIGHT));

        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { moveFocus(e.getPoint()); }
            @Override public void mouseDragged(MouseEvent e) { moveFocus(e.getPoint()); }
            @Override public void mouseExited(MouseEvent e) { focus = null; repaint(); }
            @Override public void mousePressed(MouseEvent e) { requestFocusInWindow(); }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);

        // 편의 제공(접근성): 감독관이 허용한 수험자는 방향키로 스포트라이트를 옮길 수 있다.
        bindKey("LEFT", -KEY_STEP, 0);
        bindKey("RIGHT", KEY_STEP, 0);
        bindKey("UP", 0, -KEY_STEP);
        bindKey("DOWN", 0, KEY_STEP);

        // 마우스는 그대로 두고 휠로 스크롤하면 문제가 원 아래로 지나간다.
        // 이때는 마우스 이벤트가 생기지 않으므로, 패널이 움직일 때 원 위치를 다시 계산한다.
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                trackScroll();
            }
        });
    }

    /** 방향키 이동 허용 여부 (기본: 꺼짐) */
    public void setKeyboardEnabled(boolean enabled) {
        this.keyboardEnabled = enabled;
    }

    /**
     * 유출 추적용 워터마크 줄을 정한다 (예: "수험번호 20260001", "examguard 모의 CBT").
     * 마지막에 AI 안내 줄이 자동으로 붙는다. 인자가 없거나 모두 비면 끈다.
     */
    public void setWatermark(String... infoLines) {
        Watermark w = new Watermark(infoLines);
        this.watermark = w.isEmpty() ? null : w;
        repaint();
    }

    private void trackScroll() {
        if (current == null || !isShowing()) return;
        PointerInfo info = MouseInfo.getPointerInfo();
        if (info == null) return;
        Point p = info.getLocation();
        SwingUtilities.convertPointFromScreen(p, this);
        if (contains(p)) moveFocus(p);
    }

    private void bindKey(String key, int dx, int dy) {
        getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!keyboardEnabled) return;
                Point base = focus != null ? focus : new Point(getWidth() / 2, getHeight() / 2);
                int x = Math.max(0, Math.min(getWidth() - 1, base.x + dx));
                int y = Math.max(0, Math.min(getHeight() - 1, base.y + dy));
                moveFocus(new Point(x, y));
            }
        });
    }

    private void moveFocus(Point p) {
        focus = p;
        repaint();
    }

    public void setLayer(ProtectionLayer layer) {
        this.layer = layer;
        rebuild();
    }

    public void setRadius(int radius) {
        this.radius = radius;
        repaint();
    }

    /** CBT 화면의 [글자 크기] 버튼: 1.0 = 100% */
    public void setFontScale(double scale) {
        if (Math.abs(scale - fontScale) < 0.01) return;
        fontScale = scale;
        rebuild();
    }

    /** 문제 영역 너비를 창 크기에 맞춘다 (너무 작은 변화는 무시) */
    public void setContentWidth(int width) {
        int w = Math.max(400, Math.min(1200, width)); // 나란히 보기(화면 60%)에서도 가로 스크롤이 생기지 않게
        if (Math.abs(w - contentWidth) < 16) return;
        contentWidth = w;
        rebuild();
    }

    public void showQuestion(QuestionVariant variant, int index) {
        this.current = variant;
        this.questionIndex = index;
        this.focus = null;
        rebuild();
    }

    public void clear() {
        current = null;
        sharp = null;
        focus = null;
        repaint();
    }

    private void rebuild() {
        if (current == null) return;
        int fontSize = (int) Math.round(FONT_SIZE * fontScale);
        sharp = QuestionRenderer.render(current, questionIndex + 1, contentWidth, fontSize);
        layer.prepare(sharp);
        setPreferredSize(new Dimension(sharp.getWidth(), sharp.getHeight()));
        revalidate();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (sharp == null) return;
        Graphics2D g2 = (Graphics2D) g.create();
        draw(g2, focus, getWidth(), getHeight());
        g2.dispose();
    }

    /** 화면에 띄우지 않고 특정 위치의 모습을 이미지로 얻는다 (보고서용 캡처, 자체 테스트용) */
    public BufferedImage snapshot(Point at) {
        if (sharp == null) return null;
        BufferedImage img = new BufferedImage(sharp.getWidth(), sharp.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        draw(g2, at, img.getWidth(), img.getHeight());
        g2.dispose();
        return img;
    }

    private void draw(Graphics2D g2, Point at, int w, int h) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        RenderContext ctx = new RenderContext(sharp, at, radius);
        layer.paint(g2, ctx);
        if (watermark != null) watermark.paint(g2, w, h, layer.revealedRegion(ctx));
    }
}
