package examguard.ui;

import examguard.analysis.SuspicionScorer;
import examguard.analysis.TrajectoryRecorder;
import examguard.bridge.SuspicionSink;
import examguard.data.FileRepository;
import examguard.data.Repository;
import examguard.fingerprint.ExamGenerator;
import examguard.model.QuestionBank;
import examguard.model.Student;

import javax.swing.JFrame;
import javax.swing.JTabbedPane;
import java.nio.file.Paths;
import java.util.List;

/** 탭 네 개로 된 메인 창. 객체들을 만들어 각 탭에 연결(주입)한다. */
public class MainFrame extends JFrame {
    /** 실제로는 교수자만 아는 값. 이 값이 바뀌면 시험지도 전부 달라진다. */
    private static final String SECRET_KEY = "class-2026-final-secret";

    public MainFrame() {
        super("시험 공정성 보호 시스템 (프로토타입)");

        List<Student> roster = Student.createRoster(40);
        QuestionBank bank = QuestionBank.createSample();
        ExamGenerator generator = ExamGenerator.createDefault(bank, SECRET_KEY);
        TrajectoryRecorder recorder = new TrajectoryRecorder();
        SuspicionScorer scorer = SuspicionScorer.createDefault();
        Repository repository = new FileRepository(Paths.get("data"));

        DashboardTab dashboard = new DashboardTab(recorder, scorer);
        SuspicionSink sink = SuspicionSink.fromConfig(); // 설정 없으면 NullSink = 단독 실행
        System.err.println("[연동] " + sink);
        ExamTab exam = new ExamTab(roster, generator, recorder, scorer, repository, dashboard, sink);
        PreviewTab preview = new PreviewTab(roster, generator);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("① 응시 시작", exam);
        tabs.addTab("② 감독 대시보드", dashboard);
        tabs.addTab("③ 시험지 미리보기", preview);
        setContentPane(tabs);

        for (String w : generator.validate()) System.err.println("[문제 은행 경고] " + w);

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1120, 780);
        setLocationRelativeTo(null);
    }
}
