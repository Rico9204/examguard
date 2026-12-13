package examguard.ui;

import examguard.display.ProtectionLayer;
import examguard.display.ZeroInfoSpotlightLayer;

/**
 * 다음에 여는 시험에 쓸 설정. 감독관 화면의 [시험 설정] 탭이 바꾸고, 수험자 화면이 시험을 열 때 읽는다.
 * 수험자 전용 실행(run.bat student)에서는 기본값 그대로 쓴다.
 */
final class ExamSettings {
    /** 보호 방식. 기본은 부분 표시(원), 비교용으로 보호 없음 */
    ProtectionLayer layer = new ZeroInfoSpotlightLayer();
    /** 보이는 원 크기 (px) */
    int radius = 90;
    /** 편의 제공: 방향키로도 원을 옮김 (마우스를 쓰기 어려운 수험자) */
    boolean keyboard;
    /** 나란히 보기: 시험 창 왼쪽 60%, 감독관 화면 오른쪽 40% + 웹캠 (시연용) */
    boolean sideBySide = true;
}
