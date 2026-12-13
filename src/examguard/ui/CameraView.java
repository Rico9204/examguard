package examguard.ui;

import examguard.suspicion.DemoServer;
import examguard.ui.cbt.CbtStyle;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * 카메라 감지 페이지(브라우저)가 서버로 보낸 화면을 띄운다. 인식 표시(얼굴·손 점)가 그려진 상태로 온다.
 * Java에는 카메라·인식 기능이 없어서, 인식은 브라우저가 하고 여기서는 결과 화면만 보여 준다.
 */
final class CameraView extends JComponent {
    /** 이보다 오래 새 화면이 없으면 끊긴 것으로 본다 */
    private static final long STALE_MS = 3_000;

    private BufferedImage image;
    private long shownAt;
    private String waiting = "카메라 화면 없음";

    CameraView() {
        setPreferredSize(new Dimension(320, 240));
        setMinimumSize(new Dimension(160, 120));
        new Timer(100, e -> poll()).start(); // 브라우저는 초당 약 8장을 보낸다
    }

    /** 화면이 없을 때 보일 안내 */
    void setWaiting(String text) {
        waiting = text;
        repaint();
    }

    /** 최근 화면을 받고 있는지 */
    boolean live() {
        return image != null && System.currentTimeMillis() - DemoServer.frameAt() < STALE_MS;
    }

    private void poll() {
        long at = DemoServer.frameAt();
        if (at != shownAt) {
            shownAt = at;
            byte[] b = DemoServer.frame();
            try {
                if (b != null) image = ImageIO.read(new ByteArrayInputStream(b));
            } catch (IOException e) {
                // 깨진 한 장은 건너뛰고 다음 장을 기다린다
            }
            repaint();
        } else if (image != null && !live()) {
            repaint(); // 끊김 표시로 바꾼다
        }
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(new Color(24, 28, 36));
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (live()) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            double s = Math.min(getWidth() / (double) image.getWidth(), getHeight() / (double) image.getHeight());
            int w = (int) (image.getWidth() * s), h = (int) (image.getHeight() * s);
            g.drawImage(image, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
        } else {
            g.setColor(new Color(170, 178, 192));
            g.setFont(CbtStyle.font(Font.PLAIN, 13));
            drawCentered(g, image == null ? waiting : "카메라 화면이 끊겼습니다");
        }
        g.dispose();
    }

    /** 가운데에 글을 쓴다. 폭이 모자라면 단어 단위로 줄을 바꾼다. */
    private void drawCentered(Graphics2D g, String text) {
        FontMetrics fm = g.getFontMetrics();
        java.util.List<String> lines = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (fm.stringWidth(next) > getWidth() - 24 && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        lines.add(line.toString());
        int y = (getHeight() - lines.size() * fm.getHeight()) / 2 + fm.getAscent();
        for (String l : lines) {
            g.drawString(l, (getWidth() - fm.stringWidth(l)) / 2, y);
            y += fm.getHeight();
        }
    }
}
