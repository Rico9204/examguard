package examguard.fingerprint;

/**
 * 시험지 템플릿 문장에 학생별 변형을 넣는 층 (현재는 NumericLayer: 숫자 개인화).
 * 새 템플릿 변형을 이 인터페이스로 추가하면 ExamGenerator는 고칠 필요가 없다 (다형성).
 * (화면 워터마크는 템플릿이 아니라 렌더링이라 여기가 아니라 display.Watermark가 맡는다.)
 */
public interface FingerprintLayer {
    String getName();

    /** 템플릿 문장에 이 층의 표시를 적용한 결과를 돌려준다. */
    String apply(String text, VariantContext ctx);
}
