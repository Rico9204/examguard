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
 * 실행: java -cp out examguard.suspicion.DemoServer  (또는 run.bat supervisor)
 * 실제 BLE는 별도로 python webcam-demo/ble_scan.py 를 켜야 한다.
 */
public final class DemoServer {
    static final int PORT = 8787;
    static final long LIVE_KEEP_MS = 90_000; // 백그라운드 탭은 신호가 1분까지 늦어질 수 있다
    static final long BLE_KEEP_MS = 5_000;
    static final Path DEMO = ProjectFiles.resolve("webcam-demo");
    static final Path DASHBOARD = ProjectFiles.resolve("results", "supervisor_dashboard.html");

    /** 좌석별 실시간 점수 (웹캠 시연 + examguard 응시 클라이언트) */
    static final LiveSeats seats = new LiveSeats(LIVE_KEEP_MS);
    private static final int MAX_FRAME = 1_000_000;
    private static volatile long bleAt;
    private static volatile byte[] ble;

    public static LiveSeats seats() { return seats; }

    /** 카메라 감지 페이지가 보낸 마지막 화면(인식 표시가 그려진 JPEG). Swing 화면이 이것을 띄운다. 영상은 이 컴퓨터 안에서만 오간다. */
    private static volatile byte[] frame;
    private static volatile long frameAt;

    /** 마지막 카메라 화면 (없으면 null) */
    public static byte[] frame() { return frame; }

    /** 마지막 카메라 화면을 받은 시각 (ms, 없으면 0) */
    public static long frameAt() { return frameAt; }

    public static void main(String[] args) throws IOException {
        start();
    }

    /** 서버를 켠다. 포트가 이미 쓰이면 IOException (시험 앱은 서버 없이 계속한다). */
    public static void start() throws IOException {
        if (!Files.isRegularFile(DEMO.resolve("index.html"))) {
            throw new IOException("webcam-demo 폴더를 찾지 못했습니다: " + DEMO + " (examguard 프로젝트 폴더에서 실행하세요)");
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
        if (ex.getRequestMethod().equals("POST") && path.equals("/frame")) {
            // image/jpeg도 단순 요청이 아니라서 다른 사이트의 요청은 preflight에서 막힌다
            if (!"image/jpeg".equalsIgnoreCase(ex.getRequestHeaders().getFirst("Content-Type"))) { send(ex, 403, "text/plain", new byte[0]); return; }
            byte[] b = ex.getRequestBody().readNBytes(MAX_FRAME + 1);
            if (b.length == 0 || b.length > MAX_FRAME) { send(ex, 413, "text/plain", new byte[0]); return; }
            frame = b;
            frameAt = System.currentTimeMillis();
            json(ex, "{}");
            return;
        }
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
            case "/live" -> json(ex, seats.json(System.currentTimeMillis())); // 실시간 좌석 목록
            case "/dashboard" -> file(ex, DASHBOARD, "text/html; charset=utf-8");
            default -> {
                Path f = DEMO.resolve(path.equals("/") ? "index.html" : path.substring(1)).normalize();
                String name = f.toString();
                String type = name.endsWith(".html") ? "text/html; charset=utf-8" : name.endsWith(".js") ? "text/javascript; charset=utf-8" : name.endsWith(".mp4") ? "video/mp4" : "application/octet-stream";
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
                LiveScore score = seats.webcamScore();
                score.window(seen);
                json(ex, score.stateJson());
            }
            case "/reset" -> { // 웹캠 페이지가 보고 있는 좌석의 점수만 초기화 (그 좌석의 응시 클라이언트 신호도 함께 지워진다)
                LiveScore score = seats.webcamScore();
                score.reset();
                json(ex, score.stateJson());
            }
            case "/seat" -> { // 웹캠 페이지가 보고 있는 좌석(1~40, 시험장 한 곳). 1초마다 보내 연결을 알린다
                int n;
                try { n = Integer.parseInt(q.getOrDefault("n", "")); } catch (NumberFormatException e) { n = 0; }
                if (n < 1 || n > LiveSeats.ROOM_SEATS) { send(ex, 400, "text/plain", new byte[0]); return; }
                seats.linkWebcam(n - 1, System.currentTimeMillis());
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
                if (m.seat() < 1 || m.seat() > LiveSeats.ROOM_SEATS) { send(ex, 400, "text/plain", new byte[0]); return; }
                seats.applyExam(m, System.currentTimeMillis());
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
