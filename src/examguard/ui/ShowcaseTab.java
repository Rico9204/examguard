package examguard.ui;

import examguard.model.ExamPaper;
import examguard.model.QuestionVariant;
import examguard.model.Student;
import examguard.suspicion.LiveSeats;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 발표용 소개 화면: 이 프로그램이 무엇을 하고 무엇을 하지 않는지 한 화면에 보여 준다.
 * 시험지·정답은 보여 주지 않는다 (감독관 담합 통로가 되지 않도록). 옆자리 시험지 비교 수치는 지금 문제은행으로 그 자리에서 계산한다.
 */
final class ShowcaseTab extends JPanel {
    private static final Color GOOD = new Color(28, 133, 86);
    private static final Color INFO = new Color(38, 99, 186);
    private static final Color PART = new Color(200, 128, 16);
    private static final Color FAIL = new Color(184, 58, 58);
    private static final Color NONE = new Color(150, 158, 170);

    ShowcaseTab(ExamSetup setup) {
        super(new BorderLayout());
        setBackground(CbtStyle.BACKGROUND);

        Page page = new Page();
        page.add(header());
        page.add(section("보호 기능", "숫자는 자체 점검(SelfTest) 결과입니다."));
        page.add(cards(setup));
        page.add(section("공격별 대응", ""));
        page.add(matrix());
        page.add(note("문제를 평소처럼 읽으면서 실시간으로 촬영하는 것은 소프트웨어로 막을 수 없습니다. "
                + "이 경우는 소지품 검사, 전파 탐지, 감독관 확인으로 대응해야 합니다."));
        page.add(section("한계와 제외한 기능", "자세한 내용은 README에 있습니다."));
        page.add(bottom());
        page.add(Box.createVerticalStrut(24));

        JScrollPane scroll = new JScrollPane(page);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll, BorderLayout.CENTER);
    }

    // ── 맨 위: 무엇인가 + 운영 원칙

    private JComponent header() {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setBackground(CbtStyle.NAVY);
        p.setBorder(BorderFactory.createEmptyBorder(26, 32, 24, 32));
        JLabel title = CbtStyle.label("시험 공정성 보호 시스템", Font.BOLD, 28, Color.WHITE);
        JTextArea sub = text("스마트 안경이나 초소형 카메라를 이용한 부정행위에 대응하는 CBT 시험 프로그램입니다. "
                + "기기 반입은 소지품 검사와 감독으로 막고, 이 프로그램은 화면 촬영을 어렵게 하고 유출 출처를 남기며 감독관의 확인을 돕습니다.",
                15, new Color(214, 224, 240));
        JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        chips.setOpaque(false);
        for (String s : new String[]{"자동 판정 없음", "수험자에게 점수 비공개", "감독관에게 정답 비공개"}) {
            chips.add(new Chip(s, Color.WHITE, new Color(255, 255, 255, 40), 13));
        }
        p.add(title, BorderLayout.NORTH);
        p.add(sub, BorderLayout.CENTER);
        p.add(chips, BorderLayout.SOUTH);
        return p;
    }

    // ── 가운데: 보호 장치 카드 4장

    private JComponent cards(ExamSetup setup) {
        int[] pair = neighborStats(setup);
        JPanel row = new JPanel(new GridLayout(1, 4, 14, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(0, 32, 0, 32));
        row.add(card("억제", GOOD, "부분 표시",
                "마우스 주변 원 안만 보이고 나머지는 회색 막대로 가립니다. 사진 한 장으로 문제 전체를 찍을 수 없습니다.",
                "0.00", "가려진 부분에 남은 글자 정보 (흐림 처리 방식은 0.23)", "수험자 화면"));
        row.add(card("베끼기 방지", GOOD, "응시자별 시험지",
                "문제은행에서 응시자마다 다른 문항을 뽑고 문항 순서와 보기 순서도 섞습니다. 옆 사람 답 번호를 그대로 옮겨도 맞지 않습니다.",
                pair == null ? "—" : hundredths(pair[2]) + " / " + pair[3],
                pair == null ? "계산하지 못했습니다" : "옆자리와 같은 번호에 같은 문제·같은 정답 번호인 문항 (평균). 두 시험지에 함께 나온 문항은 평균 "
                        + hundredths(pair[0]) + "개, 그중 같은 번호는 " + hundredths(pair[1]) + "개", "수험자 화면"));
        row.add(card("출처 확인", INFO, "식별 코드 워터마크",
                "화면에 응시자 식별 코드를 비스듬히 깔아 둡니다. 찍힌 사진만 보고도 누구 화면인지 알 수 있고, 코드는 수험번호를 변환한 값이라 개인정보가 드러나지 않습니다.",
                "1장 = 1명", "사진 한 장으로 응시자 확인", "수험자 화면"));
        row.add(card("확인 순서", INFO, "감독관 보조",
                "웹캠·응시 앱 신호와 답안 검사 결과를 모아 먼저 확인할 좌석을 알려 줍니다. 부정행위 여부는 감독관이 판단합니다.",
                LiveSeats.ROOM_SEATS + "석", "시험장 한 곳 기준", "실시간 감독"));
        return row;
    }

    private JComponent card(String tag, Color accent, String title, String body, String metric, String caption, String where) {
        Card c = new Card(accent);
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(BorderFactory.createEmptyBorder(20, 18, 16, 18));
        JPanel tagRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        tagRow.setOpaque(false);
        tagRow.add(new Chip(tag, accent, CbtStyle.mix(accent, Color.WHITE, 0.86), 12));
        tagRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, tagRow.getPreferredSize().height)); // 남는 높이를 먹지 않게
        c.add(left(tagRow));
        c.add(Box.createVerticalStrut(10));
        c.add(left(CbtStyle.label(title, Font.BOLD, 18, CbtStyle.INK)));
        c.add(Box.createVerticalStrut(8));
        c.add(left(text(body, 13, CbtStyle.MUTED)));
        c.add(Box.createVerticalGlue());
        c.add(Box.createVerticalStrut(14));
        c.add(left(CbtStyle.label(metric, Font.BOLD, 30, accent)));
        c.add(left(text(caption, 12, CbtStyle.MUTED)));
        c.add(Box.createVerticalStrut(12));
        c.add(left(CbtStyle.label("→ " + where, Font.PLAIN, 12, CbtStyle.NAVY_LIGHT)));
        return c;
    }

    /**
     * 지금 문제은행으로 옆자리(같은 줄 이웃 좌석) 시험지를 비교한다:
     * {같은 문항 수 평균, 같은 번호에 같은 문항 평균, 같은 번호·같은 문항·같은 정답 번호 평균, 문항 수} (×100 정수).
     */
    private static int[] neighborStats(ExamSetup setup) {
        try {
            List<ExamPaper> papers = new ArrayList<>();
            for (Student s : setup.roster) papers.add(setup.generator.generate(s));
            long shared = 0, samePos = 0, sameAnswer = 0;
            int pairs = 0;
            for (int i = 0; i + 1 < papers.size(); i++) {
                if ((i + 1) % LiveSeats.ROOM_COLS == 0) continue; // 줄 끝 좌석과 다음 줄 첫 좌석은 이웃이 아님
                List<QuestionVariant> a = papers.get(i).getVariants(), b = papers.get(i + 1).getVariants();
                Set<String> ids = new HashSet<>();
                for (QuestionVariant v : a) ids.add(v.getSource().getId());
                for (QuestionVariant v : b) if (ids.contains(v.getSource().getId())) shared++;
                for (int q = 0; q < Math.min(a.size(), b.size()); q++) {
                    if (a.get(q).getSource() != b.get(q).getSource()) continue;
                    samePos++;
                    if (a.get(q).getCorrectAnswer().equals(b.get(q).getCorrectAnswer())) sameAnswer++;
                }
                pairs++;
            }
            if (pairs == 0) return null;
            return new int[]{(int) Math.round(100.0 * shared / pairs), (int) Math.round(100.0 * samePos / pairs),
                    (int) Math.round(100.0 * sameAnswer / pairs), papers.get(0).getVariants().size()};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String hundredths(int v) {
        return String.format(java.util.Locale.ROOT, "%.1f", v / 100.0);
    }

    // ── 공격 방식별 대응표

    private JComponent matrix() {
        String[] cols = {"부분 표시", "응시자별 시험지", "워터마크", "답안·시간 검사"};
        String[][] rows = {
                {"문제 전체를 한 번에 촬영", "막음", "", "출처 확인", ""},
                {"화면을 훑으며 여러 장 촬영", "일부", "", "출처 확인", ""},
                {"읽으면서 실시간 촬영 후 AI로 풀이", "못 막음", "못 막음", "", "일부"},
                {"촬영·캡처한 문제 유출", "일부", "", "출처 확인", ""},
                {"수험자끼리 답 번호 베끼기", "", "막음", "", ""},
                {"수험자끼리 문제 내용으로 답 공유", "", "일부", "", ""},
                {"유출본을 옮겨 적어 코드 제거", "", "", "못 막음", ""},
        };
        Card box = new Card(null);
        box.setLayout(new GridBagLayout());
        box.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 6, 6, 6);
        g.fill = GridBagConstraints.HORIZONTAL;
        g.gridy = 0;
        g.gridx = 0;
        g.weightx = 1.6;
        box.add(CbtStyle.label("공격 방식", Font.BOLD, 13, CbtStyle.MUTED), g);
        for (int c = 0; c < cols.length; c++) {
            g.gridx = c + 1;
            g.weightx = 1;
            JLabel h = CbtStyle.label(cols[c], Font.BOLD, 13, CbtStyle.MUTED);
            h.setHorizontalAlignment(SwingConstants.CENTER);
            box.add(h, g);
        }
        for (int r = 0; r < rows.length; r++) {
            g.gridy = r + 1;
            g.gridx = 0;
            g.weightx = 1.6;
            box.add(CbtStyle.label(rows[r][0], Font.PLAIN, 14, CbtStyle.INK), g);
            for (int c = 1; c < rows[r].length; c++) {
                g.gridx = c;
                g.weightx = 1;
                box.add(cell(rows[r][c]), g);
            }
        }
        g.gridy = rows.length + 1;
        g.gridx = 0;
        g.gridwidth = cols.length + 1;
        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        legend.setOpaque(false);
        legend.add(dot("막음", GOOD));
        legend.add(dot("감지·출처 확인", INFO));
        legend.add(dot("일부", PART));
        legend.add(dot("못 막음", FAIL));
        box.add(legend, g);
        return padded(box);
    }

    private static JComponent cell(String s) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        p.setOpaque(false);
        if (s.isEmpty()) {
            p.add(CbtStyle.label("·", Font.PLAIN, 14, CbtStyle.LINE));
            return p;
        }
        Color c = switch (s) {
            case "막음" -> GOOD;
            case "감지", "출처 확인" -> INFO;
            case "일부" -> PART;
            case "못 막음" -> FAIL;
            default -> NONE;
        };
        p.add(new Chip(s, c, CbtStyle.mix(c, Color.WHITE, 0.86), 13));
        return p;
    }

    private static JComponent dot(String text, Color c) {
        JLabel l = CbtStyle.label(text, Font.PLAIN, 12, CbtStyle.MUTED);
        l.setIcon(new javax.swing.Icon() {
            public void paintIcon(Component k, Graphics g, int x, int y) {
                g.setColor(c);
                g.fillOval(x, y + 1, 10, 10);
            }
            public int getIconWidth() { return 10; }
            public int getIconHeight() { return 12; }
        });
        l.setIconTextGap(6);
        return l;
    }

    // ── 아래: 한계 / 버린 설계

    private JComponent bottom() {
        JPanel row = new JPanel(new GridLayout(1, 2, 14, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(0, 32, 0, 32));
        row.add(list("한계", FAIL, new String[][]{
                {"실시간 AI 커닝", "보이는 부분을 읽는 대로 찍으면 막을 수 없습니다."},
                {"훑으며 촬영", "시간이 더 걸리게 할 뿐, 감지하지는 못합니다."},
                {"너무 빠른 정답", "기준(예상 시간의 25%)을 실제 응시 기록으로 다시 정해야 합니다."},
                {"감독 서버 점수", "신호별 수치는 실제로 측정하기 전에 정한 값입니다."},
                {"시각장애 수험자", "부분 표시를 쓸 수 없어 별도 시험실이 필요합니다."},
        }));
        row.add(list("검토 후 제외한 기능", NONE, new String[][]{
                {"숫자 바꾸기·정답 일치 검사", "문항마다 수식을 만들어야 해 출제가 제한됨. 문제은행에서 응시자별로 다르게 뽑는 방식으로 대체"},
                {"마우스 궤적 판정", "실제 응시 데이터가 없어 오탐률을 잴 수 없음"},
                {"응시자별 시험지 미리보기", "감독관이 정답 번호를 알게 되어 수험자와 짤 위험이 있음"},
                {"확인 질문 중계 탐지", "응답 시간의 개인차가 중계 지연보다 커서, 느린 수험자가 의심받음"},
                {"깜빡임 마스킹", "여러 장을 평균하면 내용이 드러나고, 광과민성 발작 위험이 있음"},
                {"셀로판 안경(색 분리)", "컬러 카메라로 찍은 뒤 색만 분리하면 내용이 보임"},
                {"한 줄씩 보이기", "한 줄이 화면 폭 전체라 짧은 문제는 한두 줄로 다 읽힘"},
        }));
        return row;
    }

    private JComponent list(String title, Color accent, String[][] items) {
        Card c = new Card(accent);
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(BorderFactory.createEmptyBorder(18, 18, 16, 18));
        c.add(left(CbtStyle.label(title, Font.BOLD, 17, CbtStyle.INK)));
        c.add(Box.createVerticalStrut(10));
        for (String[] it : items) {
            c.add(left(CbtStyle.label(it[0], Font.BOLD, 14, CbtStyle.INK)));
            c.add(left(text(it[1], 13, CbtStyle.MUTED)));
            c.add(Box.createVerticalStrut(9));
        }
        return c;
    }

    // ── 공통 조각

    private static JComponent section(String title, String caption) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(26, 32, 12, 32));
        p.add(left(CbtStyle.label(title, Font.BOLD, 20, CbtStyle.NAVY)));
        if (!caption.isEmpty()) {
            p.add(Box.createVerticalStrut(4));
            p.add(left(text(caption, 13, CbtStyle.MUTED)));
        }
        return p;
    }

    private static JComponent note(String s) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(10, 32, 0, 32));
        JTextArea t = text("ⓘ  " + s, 13, CbtStyle.INK);
        t.setOpaque(true);
        t.setBackground(CbtStyle.mix(PART, Color.WHITE, 0.88));
        t.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 4, 0, 0, PART), BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        p.add(t, BorderLayout.CENTER);
        return p;
    }

    private static JComponent padded(JComponent inner) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(0, 32, 0, 32));
        p.add(inner, BorderLayout.CENTER);
        return p;
    }

    private static <T extends JComponent> T left(T c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    /**
     * 폭에 맞춰 줄바꿈되는 읽기 전용 글. JTextArea는 기본으로 "한 줄 폭"을 선호 크기로 내서 BoxLayout·GridLayout 안에서
     * 한 줄로 잘린다. 그래서 선호 폭은 작게 내고, 높이는 지금 받은 폭으로 줄바꿈했을 때의 높이로 낸다.
     */
    private static JTextArea text(String s, float size, Color color) {
        JTextArea t = new JTextArea(s) {
            @Override
            public Dimension getPreferredSize() {
                int w = getWidth() > 0 ? getWidth() : 260;
                setSize(w, Short.MAX_VALUE);
                Dimension d = super.getPreferredSize();
                setSize(w, d.height);
                return new Dimension(60, d.height);
            }

            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        t.addComponentListener(new java.awt.event.ComponentAdapter() {
            private int lastW = -1;

            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                if (t.getWidth() != lastW) { // 폭이 바뀌면 줄 수가 바뀌므로 높이를 다시 잡는다
                    lastW = t.getWidth();
                    t.revalidate();
                }
            }
        });
        t.setEditable(false);
        t.setFocusable(false);
        t.setOpaque(false);
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setFont(CbtStyle.font(Font.PLAIN, size));
        t.setForeground(color);
        t.setBorder(null);
        return t;
    }

    /** 흰 바탕 둥근 카드. accent가 있으면 위쪽에 색 띠를 그린다. */
    private static final class Card extends JPanel {
        private final Color accent;

        Card(Color accent) {
            this.accent = accent;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth() - 1, h = getHeight() - 1;
            g.setColor(new Color(0, 0, 0, 14));
            g.fillRoundRect(1, 3, w, h - 1, 14, 14);
            g.setColor(CbtStyle.PANEL);
            g.fillRoundRect(0, 0, w, h - 2, 14, 14);
            g.setColor(CbtStyle.LINE);
            g.setStroke(new BasicStroke(1));
            g.drawRoundRect(0, 0, w, h - 2, 14, 14);
            if (accent != null) {
                g.setClip(0, 0, getWidth(), 5);
                g.setColor(accent);
                g.fillRoundRect(0, 0, w, 14, 14, 14);
            }
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /** 둥근 꼬리표 */
    private static final class Chip extends JLabel {
        private final Color bg;

        Chip(String text, Color fg, Color bg, float size) {
            super(text);
            this.bg = bg;
            setFont(CbtStyle.font(Font.BOLD, size));
            setForeground(fg);
            setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(bg);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /** 세로로 쌓고 가로 폭은 창에 맞추는 스크롤 페이지 */
    private static final class Page extends JPanel implements Scrollable {
        Page() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(CbtStyle.BACKGROUND);
        }

        @Override
        public Component add(Component c) {
            ((JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
            return super.add(c);
        }

        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 18; }
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 40; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }
}
