package examguard.bridge;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 감독 서버(동료 DemoServer)로 신호를 JSON POST 한다. JDK 내장 java.net.http만 쓴다(외부 라이브러리 없음).
 *
 * 응시 화면을 절대 멈추지 않도록:
 *  - 비동기 전송(sendAsync)이라 시험 창 스레드는 기다리지 않는다.
 *  - 연결 2초·응답 3초 제한. 서버가 꺼져 있어도 시험은 그대로 진행된다.
 *  - 실패 로그는 연속 실패 중 처음 한 번만 남기고, 다시 연결되면 한 번 알린다(로그 도배 방지).
 *  - 서버 응답 내용은 쓰지 않는다(응시자 화면에 의심 점수를 보이지 않는다는 운영 원칙).
 */
public final class HttpSuspicionSink implements SuspicionSink {
    private final URI endpoint;
    private final HttpClient client;
    private final AtomicBoolean failing = new AtomicBoolean(false);

    public HttpSuspicionSink(String url) {
        URI uri = URI.create(url);
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme) || uri.getHost() == null) {
            throw new IllegalArgumentException("http(s)://호스트:포트/경로 형식이어야 합니다: " + url);
        }
        this.endpoint = uri;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    }

    @Override
    public void emit(ExamSignal signal) {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(3))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(signal.toJson(), StandardCharsets.UTF_8))
                .build();
        client.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .whenComplete((response, error) -> {
                    if (error != null) report("서버에 연결하지 못했습니다 (" + error.getClass().getSimpleName() + ")");
                    else if (response.statusCode() / 100 != 2) report("서버 응답 " + response.statusCode());
                    else if (failing.compareAndSet(true, false)) System.err.println("[연동] 서버 연결 복구: " + endpoint);
                });
    }

    private void report(String why) {
        if (failing.compareAndSet(false, true)) {
            System.err.println("[연동] 신호 전송 실패 — " + why + ". 시험은 계속됩니다: " + endpoint);
        }
    }

    @Override
    public String toString() {
        return "신호 전송: " + endpoint;
    }
}
