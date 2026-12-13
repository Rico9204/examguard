package examguard;

import examguard.ui.ExamSetup;
import examguard.ui.MainFrame;
import examguard.ui.ModeChooser;
import examguard.ui.StudentFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * 실행 시작점. 수험자 모드와 감독관 모드 중 하나로 켠다.
 *   java -cp out examguard.Main            처음 화면에서 고른다
 *   java -cp out examguard.Main student    수험자 모드 (수험번호 입력 → 시험 창)
 *   java -cp out examguard.Main admin      감독관 모드 (감독 탭, 내장 감독 서버)
 */
public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // 기본 모양으로 실행
            }
            // 운영체제 언어와 상관없이 대화상자 버튼을 한국어로
            UIManager.put("OptionPane.yesButtonText", "예");
            UIManager.put("OptionPane.noButtonText", "아니요");
            UIManager.put("OptionPane.okButtonText", "확인");
            UIManager.put("OptionPane.cancelButtonText", "취소");

            ModeChooser.Mode mode = args.length > 0 ? parse(args[0]) : null;
            if (mode == null) mode = ModeChooser.ask();
            if (mode == null) System.exit(0); // 고르지 않고 닫음

            ExamSetup setup = ExamSetup.load();
            if (mode == ModeChooser.Mode.STUDENT) new StudentFrame(setup).setVisible(true);
            else new MainFrame(setup).setVisible(true);
        });
    }

    private static ModeChooser.Mode parse(String arg) {
        return switch (arg.toLowerCase()) {
            case "student", "학생", "수험자" -> ModeChooser.Mode.STUDENT;
            case "admin", "supervisor", "감독관", "관리자" -> ModeChooser.Mode.ADMIN;
            default -> null;
        };
    }
}
