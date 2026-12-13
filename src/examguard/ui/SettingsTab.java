package examguard.ui;

import examguard.display.PlainLayer;
import examguard.display.ProtectionLayer;
import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSlider;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;

/**
 * 감독관 화면 [시험 설정]: 수험자 화면이 다음에 여는 시험의 보호 방식·원 크기·편의 제공·나란히 보기를 정한다.
 * 예전 ① 응시 시작 탭의 설정 부분. 시험은 감독관 화면이 아니라 수험자 화면에서만 연다.
 */
final class SettingsTab extends JPanel {
    SettingsTab(ExamSettings settings, boolean demo) {
        super(new BorderLayout());
        setBackground(CbtStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        JPanel page = new JPanel();
        page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
        page.setOpaque(false);
        page.add(left(CbtStyle.label("시험 설정", Font.BOLD, 20, CbtStyle.NAVY)));
        page.add(left(CbtStyle.label("수험자 화면에서 다음에 시작하는 시험부터 적용됩니다.", Font.PLAIN, 13, CbtStyle.MUTED)));
        page.add(Box.createVerticalStrut(14));

        JComboBox<ProtectionLayer> layer = new JComboBox<>(new ProtectionLayer[]{settings.layer, new PlainLayer()});
        layer.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof ProtectionLayer p) setText(p.getName());
                return this;
            }
        });
        layer.addActionListener(e -> settings.layer = (ProtectionLayer) layer.getSelectedItem());
        page.add(left(row("보호 방식", layer, "보호 없음은 부분 표시와 비교해 보일 때만 씁니다.")));

        JSlider radius = new JSlider(40, 220, settings.radius);
        radius.setOpaque(false);
        radius.setPreferredSize(new Dimension(200, radius.getPreferredSize().height));
        JLabel value = CbtStyle.label(settings.radius + "px", Font.PLAIN, 13, CbtStyle.INK);
        radius.addChangeListener(e -> {
            settings.radius = radius.getValue();
            value.setText(radius.getValue() + "px");
        });
        JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        r.setOpaque(false);
        r.add(radius);
        r.add(value);
        page.add(left(row("보이는 원 크기", r, null)));

        JCheckBox keyboard = check("방향키 이동 허용 (편의 제공)", settings.keyboard);
        keyboard.addActionListener(e -> settings.keyboard = keyboard.isSelected());
        page.add(left(row("편의 제공", keyboard, "마우스를 쓰기 어려운 수험자(편의 제공 신청자)에게만 켜세요. 결과에 표시됩니다.")));

        if (demo) {
            JCheckBox side = check("나란히 보기", settings.sideBySide);
            side.addActionListener(e -> settings.sideBySide = side.isSelected());
            page.add(left(row("시연 화면", side,
                    "시험을 시작하면 화면 왼쪽에 시험 창, 오른쪽에 실시간 감독 화면과 웹캠을 함께 띄웁니다. 웹캠은 크롬이나 엣지 창으로 켜집니다.")));
        }
        add(page, BorderLayout.NORTH);
    }

    private static JCheckBox check(String text, boolean on) {
        JCheckBox c = new JCheckBox(text, on);
        c.setOpaque(false);
        c.setFont(CbtStyle.font(Font.PLAIN, 14));
        return c;
    }

    /** 설정 한 줄: 이름 | 조절기 (+ 아래에 설명) */
    private static JComponent row(String name, JComponent control, String note) {
        JPanel p = new JPanel(new BorderLayout(16, 4));
        p.setBackground(CbtStyle.PANEL);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, CbtStyle.LINE),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        JLabel n = CbtStyle.label(name, Font.BOLD, 14, CbtStyle.INK);
        n.setPreferredSize(new Dimension(130, n.getPreferredSize().height));
        p.add(n, BorderLayout.WEST);
        JPanel c = new JPanel(new BorderLayout(0, 4));
        c.setOpaque(false);
        JPanel holder = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        holder.setOpaque(false);
        holder.add(control);
        c.add(holder, BorderLayout.NORTH);
        if (note != null) c.add(CbtStyle.label("<html>" + note + "</html>", Font.PLAIN, 12, CbtStyle.MUTED), BorderLayout.CENTER);
        p.add(c, BorderLayout.CENTER);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height + 40));
        return p;
    }

    private static <T extends JComponent> T left(T c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }
}
