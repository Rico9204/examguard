package examguard.ui;

import examguard.bridge.HttpSuspicionSink;
import examguard.bridge.NullSink;
import examguard.bridge.SuspicionSink;
import examguard.suspicion.DemoServer;
import examguard.suspicion.LiveSeats;
import examguard.data.FileRepository;
import examguard.data.Repository;
import examguard.fingerprint.ExamGenerator;
import examguard.model.QuestionBank;
import examguard.model.Student;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import java.nio.file.Paths;
import java.util.List;

/**
 * 소개 탭 + 탭 네 개로 된 메인 창. 객체들을 만들어 각 탭에 연결(주입)한다.
 * 학생별 시험지(정답 번호)는 감독관 화면에 보여 주지 않는다 — 감독관이 수험자와 짜고 답을 넘기는 통로가 되기 때문.
 */
public class MainFrame extends JFrame {
    /** 실제로는 교수자만 아는 값. 이 값이 바뀌면 시험지도 전부 달라진다. */
    private static final String SECRET_KEY = "class-2026-final-secret";

    public MainFrame() {
        super("시험 공정성 보호 시스템 (프로토타입)");

        List<Student> roster = Student.createRoster(LiveSeats.ROOM_SEATS); // 시험장 한 곳: 응시자 번호 = 좌석 번호
        QuestionBank.Loaded loaded = QuestionBank.loadDefault(); // questions/ 폴더의 문제 파일
        QuestionBank bank = loaded.bank;
        System.err.println("[문제 은행] " + loaded.source);
        ExamGenerator generator = ExamGenerator.createDefault(bank, SECRET_KEY)
                .withQuestionsPerCategory(bank.getQuestionsPerCategory());
        Repository repository = new FileRepository(Paths.get("data"));

        DashboardTab dashboard = new DashboardTab();
        // 감독 서버를 이 프로세스 안에서 같이 켠다 (감독관·웹캠 탭이 점수를 직접 읽고, 카메라 감지 페이지도 같은 서버를 쓴다)
        boolean serverUp = true;
        try {
            DemoServer.start();
        } catch (java.io.IOException e) {
            serverUp = false;
            System.err.println("[감독 서버] 켜지 못했습니다: " + e.getMessage());
        }
        SuspicionSink sink = SuspicionSink.fromConfig(); // 주소를 따로 주면 그쪽으로 보낸다
        if (sink == NullSink.INSTANCE && serverUp) sink = new HttpSuspicionSink("http://127.0.0.1:8787/exam-signal");
        System.err.println("[연동] " + sink);
        ExamTab exam = new ExamTab(roster, generator, repository, dashboard, sink);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("시스템 소개", new ShowcaseTab()); // 발표용 첫 화면 (시험지·정답은 보여 주지 않음)
        tabs.addTab("① 응시 시작", exam);
        tabs.addTab("② 감독 대시보드", dashboard);
        tabs.addTab("③ 감독관 확인 (좌석)", new SupervisorTab());
        tabs.addTab("④ 웹캠 시연", new WebcamTab(serverUp));
        setContentPane(tabs);

        for (String w : generator.validate()) System.err.println("[문제 은행 경고] " + w);

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1120, 780);
        setLocationRelativeTo(null);

        if (!loaded.errors.isEmpty()) {
            for (String e : loaded.errors) System.err.println("[문제 파일 오류] " + e);
            SwingUtilities.invokeLater(() -> showQuestionFileErrors(loaded));
        }
    }

    /** 문제 파일 오류를 알린다 (출제는 기본 시연 문제로 계속). 오류가 많으면 앞 15개만 보여 준다. */
    private void showQuestionFileErrors(QuestionBank.Loaded loaded) {
        List<String> e = loaded.errors;
        StringBuilder sb = new StringBuilder("문제 파일에 고칠 곳이 있어 기본 시연 문제로 실행합니다.\n\n");
        for (int i = 0; i < Math.min(15, e.size()); i++) sb.append("• ").append(e.get(i)).append('\n');
        if (e.size() > 15) sb.append("… 외 ").append(e.size() - 15).append("개 (콘솔 창에 전부 표시)\n");
        sb.append("\n작성 방법: questions/_작성법.txt");
        JOptionPane.showMessageDialog(this, sb.toString(), "문제 파일 오류", JOptionPane.WARNING_MESSAGE);
    }
}
