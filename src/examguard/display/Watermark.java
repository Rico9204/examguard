package examguard.display;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.util.ArrayList;
import java.util.List;

/**
 * 화면 전체에 비스듬히(대각선) 반복해 찍는 반투명 워터마크. 한 칸은 여러 줄로 쌓인다
 * (원격수업 영상에서 흔히 보는 형식: 수험번호·시험 정보·안내가 함께 박힌다).
 *
 * 역할(유출 추적):
 *  - 수험번호·시험 정보가 사진/화면 캡처 유출본에 그대로 박혀 "누구 화면인지"를 가리킨다.
 *  - "DO NOT USE AI" 문구로 외부 AI 풀이를 억제한다.
 *
 * 설계: 보호 레이어와 무관하게 ExamPanel이 맨 위에 덧그린다. 다만 스포트라이트로 "지금 보여지는 영역"
 *       (원/줄)에는 찍지 않아 문제 풀이를 방해하지 않는다 — 그 영역은 paint()에 exclude로 넘어온다.
 */
public class Watermark {
    /** 유출본엔 남되 화면에선 거슬리지 않게 옅은 농도 (은은하게) */
    private static final Color INK = new Color(0, 0, 0, 26);
    /** 글자 크기·굵기를 한 가지로 통일 */
    private static final Font FONT = new Font(Font.SANS_SERIF, Font.BOLD, 15);
    /** 매 칸 마지막에 늘 붙는 안내 줄 */
    private static final String NOTICE = "DO NOT USE AI";
    private static final double ANGLE = Math.toRadians(-28);

    private final List<String> lines = new ArrayList<>();

    /** infoLines 예: ("ID 20260001", "examguard CBT"). 마지막 줄에 안내 문구가 자동으로 붙는다. */
    public Watermark(String... infoLines) {
        if (infoLines != null) {
            for (String s : infoLines) {
                if (s != null && !s.trim().isEmpty()) lines.add(s.trim());
            }
        }
        if (!lines.isEmpty()) lines.add(NOTICE); // 안내 줄은 식별 정보가 있을 때만
    }

    public boolean isEmpty() {
        return lines.isEmpty();
    }

    /**
     * 폭 w·높이 h 영역에 대각선으로 타일처럼 반복해 찍는다 (한 칸 = 여러 줄 블록).
     * exclude(지금 보여지는 원/줄 영역)가 있으면 그 안에는 찍지 않는다. null이면 전체에 찍는다.
     */
    public void paint(Graphics2D base, int w, int h, Shape exclude) {
        if (isEmpty() || w <= 0 || h <= 0) {
            return;
        }
        Graphics2D g = (Graphics2D) base.create();
        // 회전 전(= 화면 좌표)에서 "보여지는 영역"을 오려 둔다. 그 뒤 회전해 글자를 찍는다.
        if (exclude != null) {
            Area clip = new Area(new Rectangle(0, 0, w, h));
            clip.subtract(new Area(exclude));
            g.clip(clip);
        }
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(INK);
        g.setFont(FONT);
        g.rotate(ANGLE, w / 2.0, h / 2.0);

        FontMetrics fm = g.getFontMetrics();
        int lineH = fm.getHeight();
        int blockH = lineH * lines.size();
        int blockW = 0;
        for (String s : lines) blockW = Math.max(blockW, fm.stringWidth(s));

        int stepX = blockW + 200; // 블록 사이 가로 간격 (성기게)
        int stepY = blockH + 140; // 블록 사이 세로 간격 (성기게)

        int row = 0;
        // 회전 때문에 영역 밖에서 시작해 영역을 넉넉히 덮는다.
        for (int y = -h; y < 2 * h; y += stepY, row++) {
            int offset = (row & 1) == 0 ? 0 : stepX / 2; // 줄마다 반 칸씩 엇갈리게 (벽돌 패턴)
            for (int x = -w - offset; x < 2 * w; x += stepX) {
                for (int i = 0; i < lines.size(); i++) {
                    g.drawString(lines.get(i), x, y + i * lineH);
                }
            }
        }
        g.dispose();
    }
}
