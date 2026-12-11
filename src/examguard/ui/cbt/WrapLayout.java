package examguard.ui.cbt;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

/**
 * 폭이 모자라면 다음 줄로 넘기는 FlowLayout.
 * FlowLayout은 한 줄 높이만 알려 줘서, 좁은 창·고배율 화면에서 넘친 요소가 잘리거나 겹친다.
 * install()로 붙이면 창 크기가 바뀔 때 줄 수를 다시 계산한다.
 */
final class WrapLayout extends FlowLayout {
    WrapLayout(int align, int hgap, int vgap) {
        super(align, hgap, vgap);
    }

    /** 패널에 이 배치를 붙이고, 폭이 바뀌면 필요한 높이를 다시 알리게 한다 */
    static void install(Container panel, int align, int hgap, int vgap) {
        panel.setLayout(new WrapLayout(align, hgap, vgap));
        panel.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (panel.getPreferredSize().height != panel.getHeight()) panel.revalidate();
            }
        });
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return layoutSize(target, true);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        Dimension d = layoutSize(target, false);
        d.width -= getHgap() + 1;
        return d;
    }

    private Dimension layoutSize(Container target, boolean preferred) {
        synchronized (target.getTreeLock()) {
            int targetWidth = target.getSize().width;
            for (Container c = target; targetWidth == 0 && c.getParent() != null; ) { // 아직 배치 전이면 부모 폭
                c = c.getParent();
                targetWidth = c.getSize().width;
            }
            if (targetWidth == 0) targetWidth = Integer.MAX_VALUE;
            Insets in = target.getInsets();
            int hgap = getHgap(), vgap = getVgap();
            int maxWidth = targetWidth - (in.left + in.right + hgap * 2);
            Dimension dim = new Dimension(0, 0);
            int rowWidth = 0, rowHeight = 0;
            for (Component m : target.getComponents()) {
                if (!m.isVisible()) continue;
                Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                if (rowWidth > 0 && rowWidth + hgap + d.width > maxWidth) {
                    addRow(dim, rowWidth, rowHeight);
                    rowWidth = 0;
                    rowHeight = 0;
                }
                if (rowWidth > 0) rowWidth += hgap;
                rowWidth += d.width;
                rowHeight = Math.max(rowHeight, d.height);
            }
            addRow(dim, rowWidth, rowHeight);
            dim.width += in.left + in.right + hgap * 2;
            dim.height += in.top + in.bottom + vgap * 2;
            return dim;
        }
    }

    private void addRow(Dimension dim, int rowWidth, int rowHeight) {
        dim.width = Math.max(dim.width, rowWidth);
        if (dim.height > 0) dim.height += getVgap();
        dim.height += rowHeight;
    }
}
