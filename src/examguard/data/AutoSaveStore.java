package examguard.data;

import examguard.analysis.Sample;
import examguard.exam.ExamSession;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 응시 중 임시 저장 (30초마다, 그리고 창을 닫을 때). 수험자마다 파일 하나: {@code <학번>.autosave}.
 * 정전·오류로 꺼져도 같은 수험자로 다시 열면 답안·경과 시간·문항별 시간·궤적을 이어 받는다.
 * 궤적도 함께 저장하므로 "훑고 나서 창을 닫아 기록을 지우는" 우회가 통하지 않는다.
 *
 * <p>쓰는 도중 꺼져도 이전 파일이 깨지지 않게 임시 파일에 다 쓴 뒤 바꿔치기한다.
 *
 * <pre>
 * examguard-autosave 1
 * elapsed=125
 * times=12000;30500;0
 * answer=0:3            (답은 URL 인코딩)
 * sample=120,45,1700000000000,0,90,MOUSE   (x,y,시각,문항,반경,입력 종류)
 * </pre>
 */
public class AutoSaveStore {
    private static final String HEADER = "examguard-autosave 1";

    /** 불러온 진행 상황. ExamSession.restore와 TrajectoryRecorder.addAll에 그대로 넘긴다. */
    public static class Progress {
        public final Map<Integer, String> answers;
        public final int elapsedSeconds;
        public final long[] timeSpentMs;
        public final List<Sample> samples;

        public Progress(Map<Integer, String> answers, int elapsedSeconds, long[] timeSpentMs, List<Sample> samples) {
            this.answers = answers;
            this.elapsedSeconds = elapsedSeconds;
            this.timeSpentMs = timeSpentMs;
            this.samples = samples;
        }
    }

    private final Path dir;

    public AutoSaveStore(Path dir) {
        this.dir = dir;
    }

    private Path fileOf(String studentNo) {
        return dir.resolve(studentNo + ".autosave");
    }

    public void save(ExamSession session, List<Sample> samples) throws IOException {
        Files.createDirectories(dir);
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        lines.add("elapsed=" + session.getElapsedSeconds());
        StringBuilder times = new StringBuilder();
        for (long t : session.getTimeSpentMs()) times.append(times.length() > 0 ? ";" : "").append(t);
        lines.add("times=" + times);
        for (Map.Entry<Integer, String> e : session.getAnswers().entrySet()) {
            lines.add("answer=" + e.getKey() + ":" + URLEncoder.encode(e.getValue(), "UTF-8"));
        }
        for (Sample s : samples) {
            lines.add("sample=" + s.getX() + "," + s.getY() + "," + s.getTime() + "," + s.getQuestion() + ","
                    + s.getRadius() + "," + s.getSource());
        }

        Path target = fileOf(session.getPaper().getStudent().getStudentNo());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, lines, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicNotSupported) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** 저장된 진행 상황. 없거나 읽을 수 없으면 null. */
    public Progress load(String studentNo) {
        Path file = fileOf(studentNo);
        if (!Files.isRegularFile(file)) return null;
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.isEmpty() || !HEADER.equals(lines.get(0).trim())) throw new IOException("형식이 다른 파일");
            int elapsed = 0;
            long[] times = new long[0];
            Map<Integer, String> answers = new HashMap<>();
            List<Sample> samples = new ArrayList<>();
            for (int i = 1; i < lines.size(); i++) {
                String line = lines.get(i);
                int eq = line.indexOf('=');
                if (eq < 0) continue;
                String key = line.substring(0, eq), value = line.substring(eq + 1);
                switch (key) {
                    case "elapsed":
                        elapsed = Integer.parseInt(value.trim());
                        break;
                    case "times":
                        String[] t = value.isEmpty() ? new String[0] : value.split(";");
                        times = new long[t.length];
                        for (int k = 0; k < t.length; k++) times[k] = Long.parseLong(t[k].trim());
                        break;
                    case "answer":
                        int colon = value.indexOf(':');
                        answers.put(Integer.parseInt(value.substring(0, colon)),
                                URLDecoder.decode(value.substring(colon + 1), "UTF-8"));
                        break;
                    case "sample":
                        String[] c = value.split(",");
                        samples.add(new Sample(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Long.parseLong(c[2]),
                                Integer.parseInt(c[3]), Integer.parseInt(c[4]), Sample.Source.valueOf(c[5].trim())));
                        break;
                    default:
                        break; // 모르는 항목은 무시 (이후 버전 호환)
                }
            }
            return new Progress(answers, elapsed, times, samples);
        } catch (IOException | RuntimeException ex) {
            System.err.println("[임시 저장 읽기 실패] " + file + ": " + ex.getMessage());
            return null;
        }
    }

    public void delete(String studentNo) {
        try {
            Files.deleteIfExists(fileOf(studentNo));
        } catch (IOException ex) {
            System.err.println("[임시 저장 삭제 실패] " + ex.getMessage());
        }
    }
}
