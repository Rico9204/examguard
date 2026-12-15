package examguard.analysis;

import java.util.ArrayList;
import java.util.List;

/**
 * 감독관 보조: 제출 후 "확인 권장" 항목을 만든다.
 * 이 결과는 판정이 아니라 감독관이 누구를, 무엇을 먼저 볼지 정하는 우선순위다.
 * 최종 판단과 불이익 처분은 반드시 사람이 확인한 뒤에 한다.
 * (풀이 시간으로 보던 "너무 빠른 정답"은 2026-12-15에 제거)
 */
public final class ReviewAdvisor {
    private ReviewAdvisor() {}

    public static List<String> advise(boolean keyboardMode) {
        List<String> flags = new ArrayList<>();
        if (keyboardMode) {
            flags.add("편의 제공(방향키 이동)으로 응시함. 별도 감독 기록과 함께 확인하세요");
        }
        return flags;
    }
}
