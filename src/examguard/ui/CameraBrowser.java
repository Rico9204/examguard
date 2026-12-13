package examguard.ui;

import java.awt.Desktop;
import java.awt.Rectangle;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * 카메라 감지 페이지를 브라우저 창으로 연다. 카메라와 인식은 브라우저가 하고, 화면은 시험 앱이 받아서 보여 준다.
 * 크롬이나 엣지가 있으면 주소창 없는 작은 창(--app)으로 따로 띄운다:
 * 시연 전용 프로필(data/browser-profile)을 써서 평소 쓰는 브라우저와 섞이지 않고, 카메라 허용도 한 번만 하면 된다.
 * 창이 다른 창에 가려져도 인식을 멈추지 않도록 백그라운드 절전을 끄는 옵션을 붙인다.
 * 둘 다 없으면 기본 브라우저로 연다(그때는 창을 가리지 말고 띄워 둬야 한다).
 */
final class CameraBrowser {
    static final String URL = "http://localhost:8787/?sensor&auto";

    private static Process process;
    private static boolean hooked;

    private CameraBrowser() {
    }

    /** 이미 열려 있는지 */
    static synchronized boolean isOpen() {
        return process != null && process.isAlive();
    }

    /**
     * 카메라 창을 연다. 이미 열려 있으면 아무것도 하지 않는다.
     * bounds는 Swing 좌표(화면 배율 적용 전). null이면 브라우저가 정한다.
     */
    static synchronized void open(Rectangle bounds) throws IOException {
        if (isOpen()) return;
        Path exe = findBrowser();
        if (exe == null) {
            Desktop.getDesktop().browse(URI.create(URL));
            return;
        }
        List<String> cmd = new ArrayList<>(List.of(exe.toString(),
                "--app=" + URL,
                "--user-data-dir=" + Paths.get("data", "browser-profile").toAbsolutePath(),
                "--no-first-run", "--no-default-browser-check",
                // 다른 창 뒤에 있어도 영상 처리와 타이머가 느려지지 않게 한다
                "--disable-backgrounding-occluded-windows",
                "--disable-background-timer-throttling",
                "--disable-renderer-backgrounding"));
        if (Boolean.getBoolean("examguard.fakeCamera")) { // 카메라 없는 PC에서 시연 흐름 확인용: 크롬 시험 화면을 카메라 대신 쓴다
            cmd.add("--use-fake-device-for-media-stream");
            cmd.add("--use-fake-ui-for-media-stream");
        }
        if (bounds != null) {
            // 크롬도 Swing처럼 화면 배율을 적용한 좌표를 쓴다
            cmd.add("--window-position=" + bounds.x + "," + bounds.y);
            cmd.add("--window-size=" + bounds.width + "," + bounds.height);
        }
        process = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!hooked) {
            hooked = true;
            Runtime.getRuntime().addShutdownHook(new Thread(CameraBrowser::close)); // 시험 앱을 끄면 카메라도 끈다
        }
    }

    /** 이 앱이 연 카메라 창만 닫는다 (카메라가 꺼진다). */
    static synchronized void close() {
        if (process == null) return;
        process.descendants().forEach(ProcessHandle::destroy);
        process.destroy();
        process = null;
    }

    private static Path findBrowser() {
        List<Path> c = new ArrayList<>();
        for (String env : new String[]{"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) {
            String base = System.getenv(env);
            if (base == null) continue;
            c.add(Paths.get(base, "Google", "Chrome", "Application", "chrome.exe"));
            c.add(Paths.get(base, "Microsoft", "Edge", "Application", "msedge.exe"));
        }
        // 크롬을 먼저, 없으면 엣지(Windows 기본 설치)
        c.sort((a, b) -> Boolean.compare(!a.toString().endsWith("chrome.exe"), !b.toString().endsWith("chrome.exe")));
        for (Path p : c) if (Files.isRegularFile(p)) return p;
        return null;
    }
}
