package examguard.suspicion;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * examguard 프로젝트 폴더 안의 파일 찾기. 실행 위치(작업 폴더)가 examguard가 아니어도 동작하도록
 * (예: VS Code에서 상위 폴더를 열고 실행) 작업 폴더 → 그 아래 examguard 폴더 순으로 찾는다.
 * 기존 kr.examguard.suspicion은 Maven 리소스(/dashboard.html)와 작업 폴더 상대 경로를 썼는데,
 * examguard는 javac만 쓰므로 HTML 템플릿을 이 패키지 소스 폴더에 두고 여기서 읽는다.
 */
final class ProjectFiles {
    private ProjectFiles() {}

    /** examguard 프로젝트 폴더 (src/examguard가 있는 곳). 못 찾으면 작업 폴더. */
    static Path root() {
        Path cwd = Path.of("").toAbsolutePath().normalize();
        for (Path c : new Path[]{cwd, cwd.resolve("examguard")}) {
            if (Files.isDirectory(c.resolve("src").resolve("examguard"))) return c;
        }
        return cwd;
    }

    static Path resolve(String first, String... more) {
        return root().resolve(Path.of(first, more)).normalize();
    }

    /** 이 패키지의 HTML 템플릿: 클래스패스(빌드 시 복사됨) → 소스 폴더 순으로 찾는다. */
    static String template(String name) {
        try (InputStream in = ProjectFiles.class.getResourceAsStream(name)) {
            if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Path src = resolve("src", "examguard", "suspicion", name);
        try {
            return Files.readString(src, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("템플릿을 찾지 못했습니다: " + src, e);
        }
    }
}
