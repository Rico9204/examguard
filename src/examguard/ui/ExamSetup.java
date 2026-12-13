package examguard.ui;

import examguard.data.FileRepository;
import examguard.data.Repository;
import examguard.fingerprint.ExamGenerator;
import examguard.model.QuestionBank;
import examguard.model.Student;
import examguard.suspicion.LiveSeats;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.nio.file.Paths;
import java.util.List;

/** 두 모드(감독관·수험자)가 같이 쓰는 준비물: 응시자 명단, 문제 은행, 시험지 생성기, 결과 저장소. */
public final class ExamSetup {
    /** 실제로는 교수자만 아는 값. 이 값이 바뀌면 시험지도 전부 달라진다. */
    private static final String SECRET_KEY = "class-2026-final-secret";

    final List<Student> roster;
    final QuestionBank.Loaded loaded;
    final ExamGenerator generator;
    final Repository repository;

    private ExamSetup(List<Student> roster, QuestionBank.Loaded loaded, ExamGenerator generator, Repository repository) {
        this.roster = roster;
        this.loaded = loaded;
        this.generator = generator;
        this.repository = repository;
    }

    public static ExamSetup load() {
        List<Student> roster = Student.createRoster(LiveSeats.ROOM_SEATS); // 시험장 한 곳: 응시자 번호 = 좌석 번호
        QuestionBank.Loaded loaded = QuestionBank.loadDefault(); // questions/ 폴더의 문제 파일
        System.err.println("[문제 은행] " + loaded.source);
        ExamGenerator generator = ExamGenerator.createDefault(loaded.bank, SECRET_KEY)
                .withQuestionsPerCategory(loaded.bank.getQuestionsPerCategory());
        for (String w : generator.validate()) System.err.println("[문제 은행 경고] " + w);
        for (String e : loaded.errors) System.err.println("[문제 파일 오류] " + e);
        return new ExamSetup(roster, loaded, generator, new FileRepository(Paths.get("data")));
    }

    /** 수험번호로 응시자를 찾는다. 시연 편의로 좌석 번호(1~40)만 넣어도 찾는다. 없으면 null */
    Student find(String input) {
        String t = input.trim();
        for (Student s : roster) if (s.getStudentNo().equals(t)) return s;
        try {
            int seat = Integer.parseInt(t);
            for (Student s : roster) if (s.getId() == seat) return s;
        } catch (NumberFormatException ignored) {
            // 숫자가 아니면 없는 번호
        }
        return null;
    }

    /** 문제 파일 오류를 알린다 (출제는 기본 시연 문제로 계속). 오류가 많으면 앞 15개만 보여 준다. */
    void showQuestionFileErrors(Component parent) {
        List<String> e = loaded.errors;
        if (e.isEmpty()) return;
        StringBuilder sb = new StringBuilder("문제 파일에 고칠 곳이 있어 기본 시연 문제로 실행합니다.\n\n");
        for (int i = 0; i < Math.min(15, e.size()); i++) sb.append("• ").append(e.get(i)).append('\n');
        if (e.size() > 15) sb.append("… 외 ").append(e.size() - 15).append("개 (콘솔 창에 전부 표시)\n");
        sb.append("\n작성 방법: questions/_작성법.txt");
        JOptionPane.showMessageDialog(parent, sb.toString(), "문제 파일 오류", JOptionPane.WARNING_MESSAGE);
    }
}
