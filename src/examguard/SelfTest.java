package examguard;

import examguard.analysis.RuleResult;
import examguard.analysis.Sample;
import examguard.analysis.SuspicionReport;
import examguard.analysis.SuspicionScorer;
import examguard.analysis.TrajectoryRecorder;
import examguard.analysis.TrajectorySimulator;
import examguard.bridge.ExamSignal;
import examguard.bridge.HttpSuspicionSink;
import examguard.bridge.NullSink;
import examguard.display.ExamPanel;
import examguard.display.LineRulerLayer;
import examguard.display.ZeroInfoSpotlightLayer;
import examguard.display.PlainLayer;
import examguard.display.ProtectionLayer;
import examguard.display.SpotlightLayer;
import examguard.fingerprint.ExamGenerator;
import examguard.model.ExamPaper;
import examguard.model.IntExpr;
import examguard.model.QuestionBank;
import examguard.model.QuestionFile;
import examguard.model.QuestionVariant;
import examguard.model.Student;

import com.sun.net.httpserver.HttpServer;

import javax.imageio.ImageIO;
import java.awt.Point;
import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 화면 없이 핵심 기능을 점검하는 자체 테스트.
 *   java -cp out examguard.SelfTest              궤적 판정·베끼기 탐지 등 자체 점검
 *   java -cp out examguard.SelfTest --screens 폴더   보호 방식별 화면 캡처 저장 (보고서용)
 */
public class SelfTest {
    public static void main(String[] args) throws Exception {
        List<Student> roster = Student.createRoster(40);
        ExamGenerator gen = ExamGenerator.createDefault(QuestionBank.createSample(), "class-2026-final-secret");

        System.out.println("== 1. 문제 은행 검사 ==");
        List<String> warnings = gen.validate();
        System.out.println(warnings.isEmpty() ? "경고 없음" : String.join("\n", warnings));
        System.out.println("영역별 문항 수: " + categoryCounts(gen.getBank().getQuestions()));
        ExamGenerator sampled = ExamGenerator.createDefault(gen.getBank(), "class-2026-final-secret")
                .withQuestionsPerCategory(1);
        System.out.println("영역별 1문항 균등 추출 → " + sampled.selectedQuestions().size()
                + "문항, 구성 " + categoryCounts(sampled.selectedQuestions()));

        System.out.println("\n== 2. 같은 문제, 다른 시험지 (학생01 vs 학생02, 문제 2) ==");
        System.out.println(gen.generate(roster.get(0)).getVariants().get(1).getText());
        System.out.println(gen.generate(roster.get(1)).getVariants().get(1).getText());

        System.out.println("\n== 3. 궤적 판정 (읽기 vs 훑기) ==");
        SuspicionScorer scorer = SuspicionScorer.createDefault();
        int w = 760, h = 360;
        for (int seed = 1; seed <= 4; seed++) {
            List<Sample> read = TrajectorySimulator.reading(w, h, 90, 0, 0, seed);
            print("읽기 " + seed, scorer.evaluate(read, w, h));
        }
        for (int radius : new int[]{60, 90, 140}) {
            List<Sample> sweep = TrajectorySimulator.sweep(w, h, radius, 0, 0);
            print("훑기 r=" + radius, scorer.evaluate(sweep, w, h));
        }
        List<Sample> mixed = new ArrayList<>(TrajectorySimulator.reading(w, h, 90, 0, 0, 9));
        mixed.addAll(TrajectorySimulator.sweep(w, h, 90, mixed.get(mixed.size() - 1).getTime() + 500, 0));
        print("읽다가 훑기", scorer.evaluate(mixed, w, h));
        for (int seed = 1; seed <= 2; seed++) {
            print("방향키 읽기" + seed, scorer.evaluate(TrajectorySimulator.keyReading(w, h, 90, 0, 0, seed), w, h));
        }
        print("방향키 훑기", scorer.evaluate(TrajectorySimulator.keySweep(w, h, 90, 0, 0), w, h));

        System.out.println("\n== 4. 다른 학생 정답 검사 (40명 전원) ==");
        int slipFlagged = 0, copyFlagged = 0, oneCopyFlagged = 0;
        List<ExamPaper> papers = new ArrayList<>();
        for (Student s : roster) papers.add(gen.generate(s));
        for (int s = 0; s < papers.size(); s++) {
            ExamPaper own = papers.get(s);
            ExamPaper neighbor = papers.get((s + 1) % papers.size());
            // (a) 문제 5에서 "-1"을 빼먹은 흔한 실수, 나머지는 정답
            java.util.Map<Integer, String> slip = correctAnswers(own);
            slip.put(4, String.valueOf(Integer.parseInt(own.getVariants().get(4).getCorrectAnswer()) + 1));
            if (!examguard.fingerprint.AnswerCheck.findForeignAnswers(own, slip, papers).isEmpty()) slipFlagged++;
            // (b) 옆 사람 시험지의 숫자 문항 답을 모두 베낌
            java.util.Map<Integer, String> copy = correctAnswers(own);
            for (int q : new int[]{0, 1, 4}) copy.put(q, neighbor.getVariants().get(q).getCorrectAnswer());
            if (!examguard.fingerprint.AnswerCheck.findForeignAnswers(own, copy, papers).isEmpty()) copyFlagged++;
            // (c) 한 문항만 베낌 (우연과 구분 안 되므로 보고하지 않아야 함)
            java.util.Map<Integer, String> one = correctAnswers(own);
            one.put(1, neighbor.getVariants().get(1).getCorrectAnswer());
            if (!examguard.fingerprint.AnswerCheck.findForeignAnswers(own, one, papers).isEmpty()) oneCopyFlagged++;
        }
        System.out.printf("흔한 실수(-1 빼먹기)를 부정행위로 지목: %d / 40%n", slipFlagged);
        System.out.printf("숫자 문항 3개를 옆 사람 것으로 베낌 → 지목: %d / 40%n", copyFlagged);
        System.out.printf("한 문항만 베낌 → 지목: %d / 40 (보고 안 하는 것이 정상)%n", oneCopyFlagged);

        // 보정 도구: 시간이 모두 같으면 σ=0이라 기준 = 그 시간, 퍼질수록 기준이 내려가야 함
        double same = examguard.analysis.TimeCalibration.threshold(new double[]{60, 60, 60});
        double spread = examguard.analysis.TimeCalibration.threshold(new double[]{30, 60, 120});
        if (Math.abs(same - 60) > 1e-9 || !(spread < 30)) {
            throw new AssertionError("TimeCalibration 기준 계산 오류 (" + same + ", " + spread + ")");
        }

        System.out.println("\n== 5. 개인화 난이도 조건 (학생마다 숫자가 달라도 난이도는 유지) ==");
        int zeroRemainder = 0, oddDiscount = 0;
        for (ExamPaper p : papers) {
            if (p.getVariants().get(0).getCorrectAnswer().equals("0")) zeroRemainder++;
            for (examguard.fingerprint.NumberMark m : p.getNumberMarks()) {
                if (m.getName().equals("d") && m.getValue() % 5 != 0) oddDiscount++;
            }
        }
        System.out.printf("문제 1 정답 0(나머지 없음): %d명, 문제 2 할인율이 5의 배수가 아님: %d명 (둘 다 0이어야 정상)%n",
                zeroRemainder, oddDiscount);

        System.out.println("\n== 6. 부분 표시 비교: 원(줄) 밖에 남은 글자 세부 정보 (보호 없음 화면과의 고주파 상관, 0=정보 없음) ==");
        outsideInfoCheck(gen.generate(roster.get(0)).getVariants().get(2));

        System.out.println("\n== 7. 감독 서버 연동 (bridge): 신호 형식과 전송 ==");
        bridgeCheck();

        System.out.println("\n== 8. 문제 파일 (questions/*.txt) ==");
        questionFileCheck(roster);

        if (args.length >= 2 && args[0].equals("--screens")) {
            File dir = new File(args[1]);
            dir.mkdirs();
            ExamPaper paper = gen.generate(roster.get(0));
            QuestionVariant v = paper.getVariants().get(2);
            ProtectionLayer[] layers = {new PlainLayer(), new SpotlightLayer(),
                    new ZeroInfoSpotlightLayer(), new LineRulerLayer()};
            String[] names = {"plain", "spotlight", "zeroinfo", "linemode"};
            for (int i = 0; i < layers.length; i++) {
                ExamPanel panel = new ExamPanel(new TrajectoryRecorder());
                panel.setLayer(layers[i]);
                panel.showQuestion(v, 2);
                panel.setRadius(90);
                ImageIO.write(panel.snapshot(new Point(260, 110), 0), "png",
                        new File(dir, names[i] + ".png"));
                panel.clear();
            }
            System.out.println("\n화면 캡처 저장: " + dir.getAbsolutePath());
        }
    }

    /**
     * 원(줄)을 맨 아래에 두고, 위쪽 글줄들(원 밖)에 글자 정보가 얼마나 남는지 잰다.
     * 측정 영역 = 각 글줄의 안쪽(가장자리에서 4px 이상 떨어진 곳). 가장자리를 빼야 "줄 위치(막대 테두리)"가 아니라
     * 글자 모양 정보만 본다. 밝기 그대로의 상관과 세부(픽셀 - 7×7 평균) 상관을 함께 본다.
     * 흐린 원은 흐림 커널을 알고 있으므로(상자 흐림 2회) Richardson-Lucy 디블러로 되돌려 본다 (공격자 시나리오).
     */
    static void outsideInfoCheck(QuestionVariant v) {
        ExamPanel ref = panelFor(new PlainLayer(), v);
        java.awt.image.BufferedImage plain = ref.snapshot(null, 0);
        int w = plain.getWidth(), h = plain.getHeight();
        Point at = new Point(w / 2, h - 20); // 원·줄을 맨 아래에 두어 위쪽 글줄이 모두 원 밖
        boolean[] mask = new boolean[w * h];
        for (int[] l : ZeroInfoSpotlightLayer.detectLines(plain)) {
            if (l[1] > h - 60) continue; // 원(줄)이 걸리는 아래쪽 줄은 제외
            for (int y = l[0] + 4; y <= l[1] - 4; y++) for (int x = l[2] + 4; x <= l[3] - 4; x++) mask[y * w + x] = true;
        }
        double[] p0 = gray(plain), d0 = detail(p0, w, h);

        ProtectionLayer[] layers = {new SpotlightLayer(), new ZeroInfoSpotlightLayer(), new LineRulerLayer()};
        String[] names = {"흐린 원", "정보 없는 원", "줄 단위"};
        for (int i = 0; i < layers.length; i++) {
            ExamPanel p = panelFor(layers[i], v);
            double[] g = gray(p.snapshot(at, 0));
            double raw = corr(g, p0, mask), det = corr(detail(g, w, h), d0, mask);
            System.out.printf("%-8s 원 밖 글자 정보: 밝기 %.2f · 세부 %.2f%n", names[i], raw, det);
            if (i == 0) {
                int r = Math.max(8, 20 / 2); // ExamPanel 기본: 글자 크기 20 → 흐림 반경 10
                double[] restored = richardsonLucy(g, w, h, r, 10);
                System.out.printf("%-8s 원 밖 글자 정보: 밝기 %.2f · 세부 %.2f  ← 흐림 커널을 알고 디블러(10회)로 되돌린 공격%n",
                        "  └ 디블러", corr(restored, p0, mask), corr(detail(restored, w, h), d0, mask));
            } else if (Math.abs(raw) > 0.05 || Math.abs(det) > 0.05) {
                throw new AssertionError(names[i] + "인데 원 밖에 글자 정보가 남음 (" + raw + ", " + det + ")");
            }
            p.clear();
        }
        ref.clear();
        System.out.println("  (흐린 원: 눈으로는 못 읽고 단순 디블러로도 복원 안 되지만 통계적으로 정보가 남음 → '완벽'은 증명 불가."
                + " 정보 없는 원·줄 단위: 원 밖 정보 0 → 사진 한 장엔 원(줄) 안만 담김을 증명 가능)");
    }

    private static double[] gray(java.awt.image.BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] rgb = img.getRGB(0, 0, w, h, null, 0, w);
        double[] g = new double[rgb.length];
        for (int i = 0; i < rgb.length; i++) {
            int p = rgb[i];
            g[i] = (((p >> 16) & 0xFF) * 3 + ((p >> 8) & 0xFF) * 6 + (p & 0xFF)) / 10.0;
        }
        return g;
    }

    /** 고주파 성분 (픽셀 - 7×7 평균). 가장자리 3px는 0 */
    private static double[] detail(double[] g, int w, int h) {
        double[] out = new double[g.length];
        for (int y = 3; y < h - 3; y++) {
            for (int x = 3; x < w - 3; x++) {
                double s = 0;
                for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) s += g[(y + dy) * w + x + dx];
                out[y * w + x] = g[y * w + x] - s / 49;
            }
        }
        return out;
    }

    /** mask가 true인 픽셀만으로 피어슨 상관 (한쪽이 균일하면 0) */
    private static double corr(double[] a, double[] b, boolean[] mask) {
        double sa = 0, sb = 0, saa = 0, sbb = 0, sab = 0;
        int n = 0;
        for (int i = 0; i < a.length; i++) {
            if (!mask[i]) continue;
            sa += a[i]; sb += b[i]; saa += a[i] * a[i]; sbb += b[i] * b[i]; sab += a[i] * b[i];
            n++;
        }
        double va = saa / n - Math.pow(sa / n, 2), vb = sbb / n - Math.pow(sb / n, 2);
        return va < 1e-9 || vb < 1e-9 ? 0 : (sab / n - (sa / n) * (sb / n)) / Math.sqrt(va * vb);
    }

    /** QuestionRenderer.blur와 같은 흐림 (상자 흐림을 가로·세로 2회). 가장자리는 흰색(255)으로 채움 */
    private static double[] boxBlurTwice(double[] src, int w, int h, int r) {
        double[] a = src;
        for (int pass = 0; pass < 2; pass++) a = boxBlur(boxBlur(a, w, h, r, true), w, h, r, false);
        return a;
    }

    private static double[] boxBlur(double[] src, int w, int h, int r, boolean horizontal) {
        double[] out = new double[src.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double s = 0;
                for (int k = -r; k <= r; k++) {
                    int xx = horizontal ? x + k : x, yy = horizontal ? y : y + k;
                    s += (xx < 0 || yy < 0 || xx >= w || yy >= h) ? 255 : src[yy * w + xx];
                }
                out[y * w + x] = s / (2 * r + 1);
            }
        }
        return out;
    }

    /** Richardson-Lucy 디콘볼루션: 흐림 커널(대칭)을 알 때 흐림을 되돌리는 표준 방법 */
    private static double[] richardsonLucy(double[] observed, int w, int h, int r, int iterations) {
        double[] est = observed.clone();
        for (int it = 0; it < iterations; it++) {
            double[] blurred = boxBlurTwice(est, w, h, r);
            double[] ratio = new double[est.length];
            for (int i = 0; i < ratio.length; i++) ratio[i] = observed[i] / Math.max(1e-3, blurred[i]);
            double[] corr = boxBlurTwice(ratio, w, h, r);
            for (int i = 0; i < est.length; i++) est[i] *= corr[i];
        }
        return est;
    }

    /**
     * 컴퓨터 안에 임시 서버를 띄워 실제로 JSON이 도착하는지 확인한다 (동료 서버 없이 점검 가능).
     * 서버가 꺼져 있을 때도 예외 없이 넘어가는지(시험이 멈추지 않는지) 본다.
     */
    static void bridgeCheck() throws Exception {
        SuspicionReport enough = new SuspicionReport(81, "높음", new ArrayList<>(), 300, "마우스 300", true);
        SuspicionReport few = new SuspicionReport(90, "판단 불가", new ArrayList<>(), 5, "마우스 5", false);
        String json = ExamSignal.window(7, 3, enough, List.of("깜빡임 끄기 \"F2\" 사용")).toJson();
        System.out.println("응시 중 신호: " + json);
        System.out.println("표본 부족 시 SWEEP 생략: " + ExamSignal.window(7, 1, few, List.of()).toJson());
        NullSink.INSTANCE.emit(ExamSignal.window(7, 3, enough, List.of())); // 아무 일도 없어야 정상

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        BlockingQueue<String> got = new LinkedBlockingQueue<>();
        server.createContext("/exam-signal", ex -> {
            got.add(ex.getRequestMethod() + " " + ex.getRequestHeaders().getFirst("Content-Type") + " "
                    + new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            ex.sendResponseHeaders(204, -1);
            ex.close();
        });
        server.start();
        int port = server.getAddress().getPort();
        try {
            new HttpSuspicionSink("http://127.0.0.1:" + port + "/exam-signal")
                    .emit(ExamSignal.window(7, 3, enough, List.of("깜빡임 끄기 \"F2\" 사용")));
            String received = got.poll(5, TimeUnit.SECONDS);
            System.out.println("임시 서버 수신: " + (received == null ? "실패 (5초 안에 도착하지 않음)" : received));
            System.out.println("보낸 내용과 같음: " + (received != null && received.endsWith(json)));
            Thread.sleep(300); // 클라이언트가 응답(204)을 다 읽기 전에 서버를 끄면 실패로 기록되므로 잠깐 기다림
        } finally {
            server.stop(0);
        }

        long t0 = System.nanoTime(); // 서버가 꺼진 주소로 보내도 즉시 반환되어야 한다 (비동기)
        new HttpSuspicionSink("http://127.0.0.1:" + port + "/exam-signal").emit(ExamSignal.window(7, 4, enough, List.of()));
        System.out.printf("서버 꺼짐: emit 반환까지 %.1fms (시험 화면을 막지 않음)%n", (System.nanoTime() - t0) / 1e6);
        Thread.sleep(500); // 실패 로그 한 줄이 찍히는지 확인용
    }

    /** 파일에서 읽은 문제가 코드의 시연 문제와 똑같은 시험지를 만드는지, 틀린 파일을 줄 번호와 함께 잡는지 */
    static void questionFileCheck(List<Student> roster) {
        // (1) 지금 출제되는 은행 (정보처리산업기사 형식 예시: 3과목 × 20문항, 만점 300, 90분)
        QuestionBank.Loaded active = QuestionBank.loadDefault();
        System.out.println("읽은 곳: " + active.source + (active.errors.isEmpty() ? "" : "  오류 " + active.errors));
        QuestionBank ab = active.bank;
        Map<String, Integer> perCat = new java.util.TreeMap<>();
        for (examguard.model.Question q : ab.getQuestions()) perCat.merge(q.getCategory(), 1, Integer::sum);
        System.out.println("문제은행: " + ab.getQuestions().size() + "문항 " + perCat
                + ", 영역별 출제 " + ab.getQuestionsPerCategory() + "문항, 시험 " + ab.getExamMinutes() + "분, 만점 " + ab.getMaxScore());
        ExamGenerator activeGen = ExamGenerator.createDefault(ab, "class-2026-final-secret")
                .withQuestionsPerCategory(ab.getQuestionsPerCategory());
        List<String> warn = activeGen.validate();
        ExamPaper p0 = activeGen.generate(roster.get(0)), p1 = activeGen.generate(roster.get(1));
        boolean sameItems = p0.getVariants().size() == p1.getVariants().size();
        for (int i = 0; sameItems && i < p0.getVariants().size(); i++)
            sameItems = p0.getVariants().get(i).getSource() == p1.getVariants().get(i).getSource();
        boolean codeKept = false;
        for (QuestionVariant qv : p0.getVariants()) codeKept |= qv.getText().contains("\n    ");
        System.out.printf("시험지: %d문항 %d점, 두 학생 같은 문항 %s, 코드 줄바꿈·들여쓰기 유지 %s, 경고 %s%n",
                p0.getVariants().size(), p0.getMaxScore(), sameItems ? "예" : "아니오", codeKept ? "예" : "아니오",
                warn.isEmpty() ? "없음" : warn);

        // (2) 시연 문제 파일(questions/시연/기본문제.txt)이 코드의 시연 문제와 같은 시험지를 만드는지
        java.nio.file.Path demoDir = java.nio.file.Paths.get("questions", "시연");
        if (!java.nio.file.Files.isDirectory(demoDir)) demoDir = java.nio.file.Paths.get("examguard", "questions", "시연");
        QuestionBank.Loaded loaded = QuestionBank.load(demoDir);
        if (!loaded.errors.isEmpty()) System.out.println("시연 문제 오류 " + loaded.errors);
        ExamGenerator fromFile = ExamGenerator.createDefault(loaded.bank, "class-2026-final-secret");
        ExamGenerator fromCode = ExamGenerator.createDefault(QuestionBank.createSample(), "class-2026-final-secret");
        int same = 0;
        for (Student s : roster) {
            List<QuestionVariant> a = fromFile.generate(s).getVariants(), b = fromCode.generate(s).getVariants();
            boolean eq = a.size() == b.size();
            for (int i = 0; eq && i < a.size(); i++) {
                eq = a.get(i).getText().equals(b.get(i).getText()) && a.get(i).getChoices().equals(b.get(i).getChoices())
                        && a.get(i).getCorrectAnswer().equals(b.get(i).getCorrectAnswer());
            }
            if (eq) same++;
        }
        System.out.printf("시연/기본문제.txt와 코드 시연 문제의 시험지가 같은 학생: %d / %d (문항·숫자·보기 순서·정답)%n", same, roster.size());

        Map<String, Integer> v = new HashMap<>();
        v.put("a", 23);
        v.put("b", 5);
        String[][] exprs = {{"2 + 3 * 4", "14"}, {"(2 + 3) * 4", "20"}, {"-a % b", "-3"}, {"10 / 3", "3"},
                {"a % b != 0 && b > 4", "1"}, {"!(a < b) || 0", "1"}, {"a >= 23", "1"}};
        int ok = 0;
        for (String[] e : exprs) if (String.valueOf(IntExpr.parse(e[0]).eval(v)).equals(e[1])) ok++;
        System.out.printf("계산식(우선순위·나머지·비교·논리): %d / %d 정답%n", ok, exprs.length);

        String bad = "[X1]\n영역: 수리\n유형: 숫자\n배점: 10\n문제: {{a:1-9}} 나누기 {{b:0-3}}\n정답식: a / b + c\n"
                + "[X2]\n영역: 수리\n유형: 숫자\n배점: 10\n문제: {{a:1-9}}\n정답식: a\n조건: a > 100\n"
                + "[X3]\n영역: 자바\n유형: 객관식\n문제: 보기 없음\n정답: 하나\n"
                + "[X4]\n영역: 수리\n유형: 숫자\n배점: 10\n문제: {{a:1-9}} 나누기 {{b:0-3}}\n정답식: a / b\n";
        try {
            QuestionFile.parse("틀린예시.txt", bad);
            System.out.println("틀린 문제 파일을 잡지 못함 (실패)");
        } catch (QuestionFile.Errors e) {
            String all = String.join("\n", e.getMessages());
            boolean caught = all.contains("틀린예시.txt:6") && all.contains("변수 c") // 없는 변수 (줄 번호)
                    && all.contains("[X2] 조건을 만족하는") && all.contains("[X3] '배점:'") && all.contains("[X3] 오답은")
                    && all.contains("[X4] 정답식을 계산할 수 없는"); // 0으로 나누기
            System.out.println("틀린 문제 파일 잡기 (없는 변수·불가능한 조건·빠진 배점·오답 없음·0으로 나누기): "
                    + (caught ? "모두 잡음" : "일부 놓침") + ", 오류 " + e.getMessages().size() + "개");
            if (!caught) e.getMessages().forEach(m -> System.out.println("  " + m));
        }
    }

    private static ExamPanel panelFor(ProtectionLayer layer, QuestionVariant v) {
        ExamPanel p = new ExamPanel(new TrajectoryRecorder());
        p.setLayer(layer);
        p.setRadius(90);
        p.showQuestion(v, 2);
        return p;
    }

    private static void print(String label, SuspicionReport r) {
        StringBuilder sb = new StringBuilder();
        for (RuleResult rr : r.getResults()) {
            sb.append(String.format(" | %s %.0f (%s)", rr.getRuleName(), rr.getScore() * 100, rr.getDetail()));
        }
        System.out.printf("%-10s 총점 %3d %-4s 점 %5d개%s%n", label, r.getTotal(), r.getLevel(), r.getSampleCount(), sb);
    }

    /** 영역(category) → 문항 수 */
    static java.util.Map<String, Integer> categoryCounts(List<examguard.model.Question> qs) {
        java.util.Map<String, Integer> m = new java.util.LinkedHashMap<>();
        for (examguard.model.Question q : qs) m.merge(q.getCategory(), 1, Integer::sum);
        return m;
    }

    static java.util.Map<Integer, String> correctAnswers(ExamPaper p) {
        java.util.Map<Integer, String> m = new java.util.HashMap<>();
        for (int i = 0; i < p.getVariants().size(); i++) m.put(i, p.getVariants().get(i).getCorrectAnswer());
        return m;
    }

}
