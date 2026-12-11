package examguard.data;

import examguard.analysis.RuleResult;
import examguard.analysis.Sample;
import examguard.analysis.SuspicionReport;
import examguard.model.ExamPaper;
import examguard.model.QuestionVariant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 결과를 폴더에 평문 파일로 저장한다. 한 번 제출하면 세 파일이 생긴다 (이름 앞부분: 학번_제출시각).
 * <ul>
 *   <li>{@code _summary.txt}: 사람이 읽는 요약 (점수, 의심 점수, 확인 권장 항목)</li>
 *   <li>{@code _answers.csv}: 문항별 답·정오·머문 시간 — TimeCalibration이 읽는다</li>
 *   <li>{@code _trajectory.csv}: 이동 궤적 — 판정 기준을 다시 맞출 때 쓴다</li>
 * </ul>
 * 프로토타입이라 암호화·익명화는 하지 않는다 (README "알려진 한계" 참고).
 */
public class FileRepository implements Repository {
    private final Path dir;

    public FileRepository(Path dir) {
        this.dir = dir;
    }

    public Path getDirectory() { return dir; }

    @Override
    public Path save(SessionResult r) throws IOException {
        Files.createDirectories(dir);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date(r.getSubmittedAt()));
        String base = r.getPaper().getStudent().getStudentNo() + "_" + stamp;

        Path summary = dir.resolve(base + "_summary.txt");
        Files.write(summary, summaryLines(r), StandardCharsets.UTF_8);
        Files.write(dir.resolve(base + "_answers.csv"), answerLines(r), StandardCharsets.UTF_8);
        Files.write(dir.resolve(base + "_trajectory.csv"), trajectoryLines(r.getSamples()), StandardCharsets.UTF_8);
        return summary.toAbsolutePath();
    }

    /** 머리글 + "문항,적은 답,정답,정오(O/X/-),머문 시간(초)". 적은 답에 쉼표가 있어도 뒤 두 칸은 그대로 읽힌다. */
    static List<String> answerLines(SessionResult r) {
        ExamPaper p = r.getPaper();
        long[] times = r.getTimeSpentMs();
        List<String> lines = new ArrayList<>();
        lines.add("question,answer,correct,result,seconds");
        for (int i = 0; i < p.getVariants().size(); i++) {
            QuestionVariant v = p.getVariants().get(i);
            String answer = r.getAnswers().get(i);
            String mark = answer == null ? "-" : v.isCorrect(answer) ? "O" : "X";
            double sec = i < times.length ? times[i] / 1000.0 : 0;
            lines.add((i + 1) + "," + clean(answer) + "," + clean(v.getCorrectAnswer()) + "," + mark + ","
                    + String.format(java.util.Locale.ROOT, "%.3f", sec));
        }
        return lines;
    }

    /** 머리글 + "시각(ms),x,y,문항(0부터),반경,입력 종류" */
    static List<String> trajectoryLines(List<Sample> samples) {
        List<String> lines = new ArrayList<>(samples.size() + 1);
        lines.add("time_ms,x,y,question,radius,source");
        for (Sample s : samples) {
            lines.add(s.getTime() + "," + s.getX() + "," + s.getY() + "," + s.getQuestion() + ","
                    + s.getRadius() + "," + s.getSource());
        }
        return lines;
    }

    private static List<String> summaryLines(SessionResult r) {
        ExamPaper p = r.getPaper();
        SuspicionReport rep = r.getReport();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        List<String> lines = new ArrayList<>();
        lines.add("응시자: " + p.getStudent() + (r.isKeyboardMode() ? "  [편의 제공 모드]" : ""));
        lines.add("시작: " + (r.getStartedAt() > 0 ? fmt.format(new Date(r.getStartedAt())) : "-")
                + "  ·  제출: " + fmt.format(new Date(r.getSubmittedAt())));
        lines.add("점수: " + r.getScore() + " / " + p.getMaxScore());
        lines.add("");
        lines.add("녹화 시도 의심 점수: " + (rep.isSufficient() ? rep.getTotal() + "점 (" + rep.getLevel() + ")" : "데이터 부족")
                + "  ·  " + rep.getInputSummary());
        for (RuleResult rr : rep.getResults()) {
            lines.add(String.format("  - %s: %d점  %s", rr.getRuleName(), Math.round(rr.getScore() * 100), rr.getDetail()));
        }
        lines.add("");
        lines.add("감독관 확인 권장 (판정 아님):");
        if (r.getReviewFlags().isEmpty()) lines.add("  특이사항 없음");
        for (String f : r.getReviewFlags()) lines.add("  ! " + f);
        if (!r.getForeignAnswers().isEmpty()) {
            lines.add("");
            lines.add("다른 시험지 정답과 일치한 답:");
            for (String f : r.getForeignAnswers()) lines.add("  " + f);
        }
        lines.add("");
        lines.add("문항별 답 · 머문 시간:");
        long[] times = r.getTimeSpentMs();
        for (int i = 0; i < p.getVariants().size(); i++) {
            String a = r.getAnswers().get(i);
            boolean ok = p.getVariants().get(i).isCorrect(a);
            lines.add(String.format("  %d번  답 %s (%s)  정답 %s  %d초", i + 1, a == null ? "없음" : a,
                    a == null ? "-" : ok ? "O" : "X", p.answerLabel(i), i < times.length ? times[i] / 1000 : 0));
        }
        lines.add("");
        lines.add("궤적 " + r.getSamples().size() + "점 (같은 이름의 _trajectory.csv)");
        return lines;
    }

    /** CSV 한 칸에 줄바꿈이 들어가 행이 깨지지 않게 한다. */
    private static String clean(String s) {
        return s == null ? "" : s.replace('\r', ' ').replace('\n', ' ');
    }
}
