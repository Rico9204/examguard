package examguard.data;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 제출된 응시 결과를 보관하는 저장소.
 * 인터페이스로 두어 파일 저장(FileRepository)을 DB·서버 저장으로 바꿔도 화면 코드는 그대로다 (개방-폐쇄 원칙).
 */
public interface Repository {
    /** 결과를 저장하고, 저장된 위치를 돌려준다. */
    Path save(SessionResult result) throws IOException;
}
