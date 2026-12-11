package examguard.suspicion;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * 웹캠 시연 서버: 시연 페이지와 감독관 화면 제공, 실시간 점수 계산, BLE 스캔 결과 중계,
 * examguard 응시 클라이언트 신호 수신(POST /exam-signal).
 * 실행: java -cp out examguard.suspicion.DemoServer  (또는 run-supervisor.bat)
 * 실제 BLE는 별도로 python webcam-demo/ble_scan.py 를 켜야 한다.
 */
public final class DemoServer {
    static final int PORT = 8787;
    static final long LIVE_KEEP_MS = 90_000; // 백그라운드 탭은 신호가 1분까지 늦어질 수 있다
    static final long BLE_KEEP_MS = 5_000;
    static final Path DEMO = ProjectFiles.resolve("webcam-demo");
    static final Path DASHBOARD = ProjectFiles.resolve("results", "supervisor_dashboard.html");

    private static final LiveScore score = new LiveScore();
    private static volatile int seat = -1;
    private static volatile long seatAt, bleAt;
    private static volatile byte[] ble;

    public static void main(String[] args) throws IOException {
        if (!Files.isRegularFile(DEMO.resolve("index.html"))) {
            System.out.println("webcam-demo 폴더를 찾지 못했습니다: " + DEMO + " (examguard 프로젝트 폴더나 그 상위 폴더에서 실행하세요)");
            System.exit(1);
        }
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT), 0);
        server.createContext("/", ex -> {
            try (ex) { handle(ex); }
        });
        server.setExecutor(Executors.newCachedThreadPool()); // 영상 전송 중에도 점수 요청을 받는다
        server.start();
        System.out.println("http://localhost:" + PORT + "/  (감독관 화면: /dashboard, Ctrl+C로 종료)");
    }

    private static void handle(HttpExchange ex) throws IOException {
        String host = ex.getRequestHeaders().getFirst("Host");
        if (!("localhost:" + PORT).equals(host) && !("127.0.0.1:" + PORT).equals(host)) { send(ex, 403, "text/plain", new byte[0]); return; }
        String path = ex.getRequestURI().getPath();
        if (ex.getRequestMethod().equals("POST")) {
            // JSON 타입을 요구하면 다른 사이트의 요청은 preflight에서 막힌다
            // "application/json; charset=utf-8"(examguard 클라이언트)도 받는다. 매개변수가 붙어도 단순 요청이 아니라서 preflight 보호는 같다
            if (!isJson(ex.getRequestHeaders().getFirst("Content-Type"))) { send(ex, 403, "text/plain", new byte[0]); return; }
            post(ex, path, query(ex.getRequestURI().getQuery()));
            return;
        }
        switch (path) {
            case "/ble" -> json(ex, ble != null && System.currentTimeMillis() - bleAt < BLE_KEEP_MS ? new String(ble, StandardCharsets.UTF_8)
                    : "{\"error\":\"BLE 스캐너가 꺼져 있습니다 (python webcam-demo/ble_scan.py)\",\"devices\":[]}");
            case "/live" -> {
                long age = System.currentTimeMillis() - seatAt;
                json(ex, seat < 0 || age > LIVE_KEEP_MS ? "{\"live\":null}"
                        : "{\"live\":" + score.liveJson(seat) + ",\"age\":" + Math.round(age / 1000.0) + "}");
            }
            case "/dashboard" -> file(ex, DASHBOARD, "text/html; charset=utf-8");
            default -> {
                Path f = DEMO.resolve(path.equals("/") ? "index.html" : path.substring(1)).normalize();
                String name = f.toString();
                String type = name.endsWith(".html") ? "text/html; charset=utf-8" : name.endsWith(".mp4") ? "video/mp4" : "application/octet-stream";
                if (f.startsWith(DEMO)) file(ex, f, type);
                else send(ex, 404, "text/plain", new byte[0]);
            }
        }
    }

    private static void post(HttpExchange ex, String path, Map<String, String> q) throws IOException {
        switch (path) {
            case "/window" -> {
                EnumSet<LiveScore.Signal> seen = EnumSet.noneOf(LiveScore.Signal.class);
                for (LiveScore.Signal s : LiveScore.Signal.values()) if ("1".equals(q.get(s.name()))) seen.add(s);
                score.window(seen);
                json(ex, score.stateJson());
            }
            case "/reset" -> { score.reset(); json(ex, score.stateJson()); }
            case "/seat" -> { // 감독관 화면에 반영할 좌석(1~300). 1초마다 보내 연결을 알린다
                int n;
                try { n = Integer.parseInt(q.getOrDefault("n", "")); } catch (NumberFormatException e) { n = 0; }
                if (n < 1 || n > Simulation.N) { send(ex, 400, "text/plain", new byte[0]); return; }
                seat = n - 1;
                seatAt = System.currentTimeMillis();
                json(ex, "{}");
            }
            case "/exam-signal" -> { // examguard 응시 클라이언트의 신호 (examguard.bridge.HttpSuspicionSink)
                ExamSignalMessage m;
                try {
                    m = ExamSignalMessage.parse(new String(ex.getRequestBody().readNBytes(65_536), StandardCharsets.UTF_8));
                } catch (IllegalArgumentException e) {
                    send(ex, 400, "text/plain; charset=utf-8", e.getMessage().getBytes(StandardCharsets.UTF_8));
                    return;
                }
                if (m.seat() < 1 || m.seat() > Simulation.N) { send(ex, 400, "text/plain", new byte[0]); return; }
                applyExamSignal(m);
                json(ex, "{}");
            }
            case "/ble" -> { // ble_scan.py가 보낸 목록을 그대로 보관한다
                ble = ex.getRequestBody().readNBytes(200_000);
                bleAt = System.currentTimeMillis();
                json(ex, "{}");
            }
            default -> send(ex, 404, "text/plain", new byte[0]);
        }
    }

    /**
     * examguard 신호를 실시간 점수에 넣는다. 감독관 화면의 실시간 좌석은 하나뿐이라(웹캠 시연과 공유)
     * 이 좌석을 실시간 좌석으로 정한다. 웹캠 시연 페이지의 좌석 번호를 examguard 응시자 번호와 같게 맞춰야 한다.
     * 모르는 신호 이름은 무시한다(보내는 쪽에 신호가 추가돼도 서버가 깨지지 않도록).
     */
    static void applyExamSignal(ExamSignalMessage m) {
        seat = m.seat() - 1;
        seatAt = System.currentTimeMillis();
        for (Map.Entry<String, Double> e : m.signals().entrySet()) {
            LiveScore.Signal s = examSignal(e.getKey());
            if (s != null) score.observe(s, e.getValue());
        }
        for (String f : m.flags()) score.note(f);
        if (m.isFinal()) score.note("답안 제출 (" + m.t() + "분)");
    }

    private static LiveScore.Signal examSignal(String name) {
        for (LiveScore.Signal s : LiveScore.Signal.values()) if (s.external && s.name().equals(name)) return s;
        return null;
    }

    static boolean isJson(String contentType) {
        return contentType != null && contentType.split(";", 2)[0].trim().equalsIgnoreCase("application/json");
    }

    private static Map<String, String> query(String q) {
        Map<String, String> m = new HashMap<>();
        if (q != null) for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            if (i > 0) m.put(kv.substring(0, i), kv.substring(i + 1));
        }
        return m;
    }

    private static void file(HttpExchange ex, Path f, String type) throws IOException {
        if (Files.isRegularFile(f)) send(ex, 200, type, Files.readAllBytes(f));
        else send(ex, 404, "text/plain", new byte[0]);
    }

    private static void json(HttpExchange ex, String body) throws IOException {
        send(ex, 200, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) ex.getResponseBody().write(body);
    }
}
