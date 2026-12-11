package examguard.suspicion;

import java.util.Random;

/** 의존성 없는 자체 점검. 실행: java -cp out examguard.suspicion.SelfTest */
public final class SelfTest {
    static int fails = 0, n = 0;
    static void check(String name, boolean ok) { n++; if (!ok) fails++; System.out.println((ok ? "PASS " : "FAIL ") + name); }

    public static void main(String[] a) {
        System.setProperty("java.awt.headless", "true");
        Config c = new Config(); c.useGlassesTrait = false; c.useItems = false;
        ScoreEngine e = new ScoreEngine(c, 3);
        check("관측이 없으면 사전 로그오즈", Math.abs(e.score(0).llr - Mathx.logit(c.prior)) < 1e-9);

        for (int t = 0; t < 30; t++) e.observe(1, SignalType.TEMPLE, t, 1);
        check("신호가 쌓이면 상한(+5)에서 멈춤", Math.abs(e.score(1).part[SignalType.TEMPLE.ordinal()] - SignalType.TEMPLE.capPos) < 1e-9);
        for (int t = 0; t < 90; t++) e.observe(2, SignalType.TEMPLE, t, 0);
        check("신호가 없으면 음의 상한(-2)에서 멈춤", Math.abs(e.score(2).part[SignalType.TEMPLE.ordinal()] + SignalType.TEMPLE.capNeg) < 1e-9);

        Config cm = new Config(); cm.useGlassesTrait = false; cm.useItems = false;
        ScoreEngine g = new ScoreEngine(cm, 1);
        for (int t = 0; t < 40; t++) for (SignalType ty : new SignalType[]{SignalType.TEMPLE, SignalType.GAZE, SignalType.LED}) g.observe(0, ty, t, 1);
        double cam = 0; for (SignalType ty : new SignalType[]{SignalType.TEMPLE, SignalType.GAZE, SignalType.LED}) cam += g.score(0).part[ty.ordinal()];
        check("웹캠 계열 합산 상한(8) 적용", cam <= cm.camGroupCap + 1e-9);

        Config ctx = new Config(); ctx.useGlassesTrait = false; ctx.useItems = false;
        ScoreEngine h = new ScoreEngine(ctx, 2); h.setGlasses(0, true); h.setGlasses(1, false);
        h.observe(0, SignalType.TEMPLE, 0, 1); h.observe(1, SignalType.TEMPLE, 0, 1);
        check("안경 착용자의 안경 접촉은 덜 의심(문맥 보정)", h.score(0).llr < h.score(1).llr);

        BleLocalizer loc = Simulation.nominalLoc();
        double[] r = new double[loc.size()]; int seat = 7 * Simulation.COLS + 9;
        for (int j = 0; j < r.length; j++) { double v = loc.mean(seat, j); r[j] = v < Simulation.THR ? Double.NaN : v; }
        double[] w = loc.posterior(r); double sum = 0, mx = 0; int arg = -1;
        for (int i = 0; i < w.length; i++) { sum += w[i]; if (w[i] > mx) { mx = w[i]; arg = i; } }
        check("BLE 사후확률 합=1", Math.abs(sum - 1) < 1e-9);
        check("잡음 없는 RSSI에서 정확한 좌석이 1위", arg == seat);
        check("아무 PC도 못 보면 null", loc.posterior(nan(loc.size())) == null);

        int ok = 0;
        for (int t = 0; t < 10; t++) {
            Random rnd = new Random(t); int stu = rnd.nextInt(300);
            var page = LineShiftWatermark.render(77 + t, 24, LineShiftWatermark.shiftsFor(stu, 3, 24, 2));
            double[] sh = LineShiftWatermark.readShifts(page, 77 + t, 24, 0, 24, 1.0);
            var d = LineShiftWatermark.match(sh, 0, 24, 3, 300, 2);
            if (d.best() == stu && d.z() > 3.3) ok++;
        }
        check("워터마크: 잡음 없는 24줄 사진 10/10 복호", ok == 10);

        var G = LiveScore.Signal.GAZE; var T = LiveScore.Signal.TOUCH; var M = LiveScore.Signal.MULTI;
        check("실시간: 관측이 없으면 -3.89 유지", live(set(), set(), set()).equals("-3.89 -3.89 -3.89"));
        check("실시간: 고개 이탈만 반복하면 4번째에 주의", live(set(G), set(G), set(G), set(G)).equals("-3.20 -2.16 -0.77 0.11"));
        check("실시간: 손 접촉 반복 가중", live(set(T), set(T), set(T)).equals("-1.37 2.42 3.11"));
        check("실시간: 얼굴 2개는 상한에서 멈춤", live(set(M), set(M), set(M)).equals("-0.61 2.11 2.11"));
        check("실시간: 두 행동이 겹쳐 반복되면 우선 확인", live(set(T, G), set(T, G), set(T, G)).equals("-0.67 4.16 6.23"));

        // examguard 연동: 보내는 쪽(bridge.ExamSignal) JSON을 받는 쪽이 그대로 읽어 점수에 넣는다
        var sent = new examguard.bridge.ExamSignal(7, 3, java.util.Map.of(examguard.bridge.ExamSignal.SWEEP, 0.81),
                java.util.List.of("깜빡임 끄기 \"F2\" 사용"), false);
        ExamSignalMessage m = ExamSignalMessage.parse(sent.toJson());
        check("연동: examguard JSON 해석 (좌석·분·신호·참고)", m.seat() == 7 && m.t() == 3 && m.signals().get("SWEEP") == 0.81
                && m.flags().equals(java.util.List.of("깜빡임 끄기 \"F2\" 사용")) && !m.isFinal());
        check("연동: 신호 이름이 양쪽에서 같음", examguard.bridge.ExamSignal.SWEEP.equals(LiveScore.Signal.SWEEP.name())
                && examguard.bridge.ExamSignal.COPY.equals(LiveScore.Signal.COPY.name()));
        boolean rejected = false;
        try { ExamSignalMessage.parse("{\"seat\":\"7\"}"); } catch (IllegalArgumentException ex) { rejected = true; }
        check("연동: 형식이 틀린 신호는 거절", rejected);

        LiveScore ls = new LiveScore();
        ls.observe(LiveScore.Signal.SWEEP, 0.81);
        double afterSweep = ls.total();
        ls.window(set()); // 웹캠 창에 아무것도 없어도 examguard 신호는 깎이지 않아야 한다
        check("연동: 궤적 신호가 점수를 올림", afterSweep > Mathx.logit(LiveScore.PRIOR));
        check("연동: 웹캠 빈 창이 examguard 신호를 깎지 않음", Math.abs(ls.total() - afterSweep) < 1e-9);
        ls.note("깜빡임 끄기 \"F2\" 사용"); ls.note("깜빡임 끄기 \"F2\" 사용");
        check("연동: 같은 참고 사항은 한 번만, JSON 이스케이프", ls.liveJson(6).split("\\[참고\\]", -1).length == 2
                && ls.liveJson(6).contains("\\\"F2\\\""));
        check("연동: Content-Type에 charset이 붙어도 JSON으로 인정", DemoServer.isJson("application/json; charset=utf-8")
                && !DemoServer.isJson("text/plain"));

        // 궤적 점수 변환: examguard.SelfTest 3번의 읽기(8~15점)·훑기(56~80점) 점수로 서버 쪽 증거 방향 확인
        var sw = LiveScore.Signal.SWEEP;
        boolean readersNotUp = true, sweepersUp = true;
        for (int total : new int[]{8, 9, 10, 15, 39}) readersNotUp &= ScoreEngine.llr(examguard.bridge.ExamSignal.sweepStrength(total), sw.p1, sw.p0) <= 0;
        for (int total : new int[]{56, 75, 77, 80}) sweepersUp &= ScoreEngine.llr(examguard.bridge.ExamSignal.sweepStrength(total), sw.p1, sw.p0) > 0;
        check("연동: 정상 읽기 궤적 점수는 의심을 올리지 않음", readersNotUp);
        check("연동: 훑기 궤적 점수는 의심을 올림", sweepersUp);

        // 여러 좌석 실시간: 응시자 PC 여러 대 + 웹캠 1대
        LiveSeats seats = new LiveSeats(90_000);
        seats.applyExam(ExamSignalMessage.parse("{\"seat\":7,\"t\":0,\"signals\":{\"SWEEP\":0.9}}"), 1_000);
        seats.applyExam(ExamSignalMessage.parse("{\"seat\":12,\"t\":0,\"signals\":{}}"), 1_000);
        String j = seats.json(2_000);
        check("좌석: 응시자 두 명이 각자 좌석으로 (점수 섞이지 않음)", seats.visibleCount(2_000) == 2
                && j.indexOf("\"seat\":6,") < j.indexOf("\"seat\":11,") && j.contains("\"seat\":11,\"total\":-3.8918"));
        seats.linkWebcam(6, 3_000);
        seats.webcamScore().window(set(T));
        check("좌석: 같은 번호의 웹캠 신호는 같은 좌석에 합쳐짐", seats.visibleCount(3_000) == 2
                && seats.json(3_000).contains("\"webcam\":true,\"exam\":true"));
        seats.applyExam(ExamSignalMessage.parse("{\"seat\":12,\"t\":9,\"signals\":{\"COPY\":1},\"final\":true}"), 4_000);
        check("좌석: 90초 넘게 끊긴 좌석은 빠지고 제출한 좌석은 남음", seats.visibleCount(200_000) == 1
                && seats.json(200_000).contains("\"seat\":11,") && seats.json(200_000).contains("\"submitted\":true"));
        LiveSeats unlinked = new LiveSeats(90_000);
        unlinked.webcamScore().window(set(T));
        check("좌석: 웹캠이 좌석을 고르기 전 창은 감독관 화면에 좌석을 만들지 않음", unlinked.visibleCount(0) == 0
                && unlinked.webcamScore().total() > Mathx.logit(LiveScore.PRIOR));
        System.out.println(n - fails + "/" + n + " 통과");
        if (fails > 0) System.exit(1);
    }
    static java.util.Set<LiveScore.Signal> set(LiveScore.Signal... s) { return java.util.Set.of(s); }
    /** 창을 차례로 넣었을 때의 점수 나열. */
    @SafeVarargs
    static String live(java.util.Set<LiveScore.Signal>... windows) {
        LiveScore score = new LiveScore();
        var out = new java.util.StringJoiner(" ");
        for (var w : windows) { score.window(w); out.add(String.format(java.util.Locale.US, "%.2f", score.total())); }
        return out.toString();
    }
    static double[] nan(int n) { double[] x = new double[n]; java.util.Arrays.fill(x, Double.NaN); return x; }
}
