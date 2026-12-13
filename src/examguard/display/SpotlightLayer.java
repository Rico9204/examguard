package examguard.display;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;

/**
 * 부분 표시 (흐린 원): 문제 전체를 흐리게 두고, 마우스 주변 원 안만 보여준다.
 * 앱에서는 쓰지 않고, 자체 점검 5번에서 정보 없는 원({@link ZeroInfoSpotlightLayer})과 비교하는 기준으로만 쓴다.
 * 사진 한 장으로는 문제 전체를 찍을 수 없다.
 */
public class SpotlightLayer implements ProtectionLayer {
    private static final Color RING = new Color(40, 90, 200, 90);
    /** 흐림 반경 (글자 크기 20 기준) */
    public static final int BLUR_RADIUS = 10;
    private BufferedImage blurred;

    /** 흐린 사본을 한 번 만들어 둔다 (정보 없는 원은 이 단계를 바꿔 흐림을 만들지 않는다) */
    @Override
    public void prepare(BufferedImage sharp) {
        blurred = QuestionRenderer.blur(sharp, BLUR_RADIUS);
    }

    @Override
    public String getName() {
        return "부분 표시 (흐린 원, 비교용)";
    }

    /**
     * 템플릿 메서드: ① 배경(드러나지 않은 부분) → ② 드러낼 모양 → ③ 그 안을 그림 → ④ 테두리.
     * 하위 클래스는 필요한 단계만 바꾼다 (예: ZeroInfoSpotlightLayer는 배경만 바꾼다).
     */
    @Override
    public void paint(Graphics2D g, RenderContext ctx) {
        drawBackground(g, ctx);
        if (ctx.getFocus() == null) return;
        Shape shape = revealShape(ctx);
        if (shape == null) return;

        Shape oldClip = g.getClip();
        g.clip(shape);
        drawRevealed(g, ctx, shape.getBounds());
        g.setClip(oldClip);

        g.setColor(RING);
        g.setStroke(new BasicStroke(2f));
        g.draw(shape);
    }

    /** 드러나지 않은 부분을 어떻게 보여줄지. 기본은 흐린 문제 */
    protected void drawBackground(Graphics2D g, RenderContext ctx) {
        if (blurred != null) g.drawImage(blurred, 0, 0, null);
    }

    /** 워터마크 제외용: 지금 드러난 영역 (초점이 없으면 null) */
    @Override
    public Shape revealedRegion(RenderContext ctx) {
        return ctx.getFocus() == null ? null : revealShape(ctx);
    }

    /** 드러낼 영역의 모양. 기본은 마우스 주변 원 */
    protected Shape revealShape(RenderContext ctx) {
        Point f = ctx.getFocus();
        int r = ctx.getRadius();
        return new Ellipse2D.Double(f.x - r, f.y - r, 2.0 * r, 2.0 * r);
    }

    /** 원 안을 어떻게 보여줄지. 하위 클래스가 바꿀 수 있다 (ZeroInfoSpotlightLayer). */
    protected void drawRevealed(Graphics2D g, RenderContext ctx, Rectangle area) {
        g.drawImage(ctx.getSharp(), 0, 0, null);
    }
}
