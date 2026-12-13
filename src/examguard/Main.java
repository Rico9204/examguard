package examguard;

import examguard.ui.App;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * 실행 시작점.
 *   java -cp out examguard.Main            시연: 수험자 화면으로 시작, 버튼으로 감독관 화면과 오감 (감독 서버 내장)
 *   java -cp out examguard.Main student    수험자 PC: 수험자 화면만 (감독관 PC 서버로 신호 전송)
 *   java -cp out examguard.Main admin      감독관 PC: 감독관 화면만 (감독 서버 내장)
 */
public class Main {
    public static void main(String[] args) {
        App.Mode mode = args.length > 0 ? parse(args[0]) : App.Mode.DEMO;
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
            App.start(mode);
        });
    }

    private static App.Mode parse(String arg) {
        return switch (arg.toLowerCase()) {
            case "student", "학생", "수험자" -> App.Mode.STUDENT;
            case "admin", "supervisor", "감독관", "관리자" -> App.Mode.ADMIN;
            default -> App.Mode.DEMO;
        };
    }
}
