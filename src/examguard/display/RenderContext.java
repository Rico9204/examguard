package examguard.display;

import java.awt.Point;
import java.awt.image.BufferedImage;

/** 보호 레이어가 한 번 그릴 때 필요한 정보 */
public class RenderContext {
    private final BufferedImage sharp;
    private final Point focus;
    private final int radius;

    public RenderContext(BufferedImage sharp, Point focus, int radius) {
        this.sharp = sharp;
        this.focus = focus;
        this.radius = radius;
    }

    public BufferedImage getSharp() { return sharp; }
    /** 마우스(또는 방향키)가 가리키는 위치. 화면 밖이면 null */
    public Point getFocus() { return focus; }
    public int getRadius() { return radius; }
}
