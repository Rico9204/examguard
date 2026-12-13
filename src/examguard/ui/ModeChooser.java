package examguard.ui;

import examguard.ui.cbt.CbtStyle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;

/** 실행할 때 수험자 모드와 감독관 모드 중 하나를 고르는 첫 화면. */
public final class ModeChooser {
    public enum Mode { STUDENT, ADMIN }

    private ModeChooser() {
    }

    /** 고른 모드. 창을 닫으면 null */
    public static Mode ask() {
        JDialog d = new JDialog((java.awt.Frame) null, "시험 공정성 보호 시스템", true);
        Mode[] chosen = {null};

        JPanel root = new JPanel(new BorderLayout(0, 18));
        root.setBackground(CbtStyle.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(26, 28, 28, 28));
        root.add(CbtStyle.label("어떤 화면으로 시작할까요?", Font.BOLD, 20, CbtStyle.NAVY), BorderLayout.NORTH);

        JPanel options = new JPanel(new GridLayout(1, 2, 16, 0));
        options.setOpaque(false);
        options.add(option("수험자", "수험번호를 넣고 시험을 봅니다.", Mode.STUDENT, chosen, d));
        options.add(option("감독관", "응시 현황, 좌석별 점수, 웹캠을 봅니다. 시연도 여기서 합니다.", Mode.ADMIN, chosen, d));
        root.add(options, BorderLayout.CENTER);

        d.setContentPane(root);
        d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        d.pack();
        d.setLocationRelativeTo(null);
        d.setVisible(true); // 고르거나 닫을 때까지 기다린다
        return chosen[0];
    }

    private static JButton option(String title, String body, Mode mode, Mode[] chosen, JDialog d) {
        JButton b = CbtStyle.button("<html><div style='width:210px; padding:6px'>"
                + "<div style='font-size:17pt; font-weight:bold'>" + title + "</div><br>"
                + "<div style='font-size:11pt; font-weight:normal'>" + body + "</div></div></html>",
                mode == Mode.STUDENT ? CbtStyle.NAVY : Color.WHITE,
                mode == Mode.STUDENT ? Color.WHITE : CbtStyle.NAVY);
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CbtStyle.NAVY, 2),
                BorderFactory.createEmptyBorder(18, 18, 18, 18)));
        b.addActionListener(e -> {
            chosen[0] = mode;
            d.dispose();
        });
        return b;
    }
}
