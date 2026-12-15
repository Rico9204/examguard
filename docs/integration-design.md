# examguard ↔ 의심도·감독 시스템 연동 설계 방향 (B안)

> 작성일 2026-12-09 · 상태: **양쪽 구현 완료, 한 저장소로 통합(2026-12-11)** · 대상: 팀 합의용
>
> **BLE 탐지 제거 (2026-12-15)**: 아래 그림·표의 BLE(`ble_scan.py`, `BleLocalizer`) 경로는 모두 제거되었습니다.
>
> **COPY 제거 (2026-12-14)**: 문항마다 `{{a:21-39}}` 숫자 변수·정답식을 만드는 방식은 출제가 제한되어 없애고, 문제은행에서
> 모든 응시자가 같은 문항을 받되 문항·보기 순서만 섞는 방식으로 바꿨다(응시자별 다른 문항 추출은 난이도 차이로 같은 날 되돌림). 숫자 차이에 기대던 다른 학생 정답 검사(`AnswerCheck`)와
> 그 신호 **COPY**도 함께 없앴다. 응시 클라이언트는 이제 **점수 신호 없이** 좌석 유지·참고 사항·제출만 보낸다(`"signals":{}`는
> 형식 호환을 위해 남김). 서버 `LiveScore`에서 COPY와 `external`·`observe` 경로를 뺐고, 예전 클라이언트가 보내는 COPY·SWEEP는 무시된다.
> 아래 본문의 COPY 관련 내용은 당시 설계 기록으로 남겨 둔다.
>
> **SWEEP 제거 (2026-12-13)**: 마우스 궤적 판정(`SuspicionScorer`와 규칙 3개, `TrajectoryRecorder`)은 기준값을 가짜 궤적으로만
> 맞춰 오탐률 같은 정량 지표가 없어 삭제했다. 응시 클라이언트는 이제 **COPY**(제출 때)와 참고 사항만 보내고, 응시 중 주기 신호는
> 점수 없이 좌석 유지용으로만 간다. 서버 `LiveScore.Signal`에서도 SWEEP를 뺐고, 예전 클라이언트가 보내는 SWEEP는 모르는 신호로 무시된다.
> 아래 본문의 SWEEP 관련 내용은 당시 설계 기록으로 남겨 둔다.
>
> **통합 (2026-12-11)**: 동료 코드를 별도 저장소로 두지 않고 이 저장소의 `examguard.suspicion` 패키지로 옮겼다(아래 §4의
> "소스를 합치지 않는다"는 전제가 바뀜. 단, 실행은 여전히 **별도 프로세스 + HTTP**라 응시 클라이언트 단독 실행은 그대로).
> - 받는 쪽: `DemoServer`에 `POST /exam-signal` 추가 → `ExamSignalMessage`(JSON 파서)로 읽어 `LiveScore.observe(SWEEP|COPY, x)`,
>   참고 사항은 `LiveScore.note`(점수 0, 같은 문장 1회). SWEEP·COPY는 `external` 신호라 웹캠 빈 창에 깎이지 않는다.
> - `ScoreEngine`/`SignalType`(합성 실험 E1~E5)은 바꾸지 않았다 — 실험 재현성 유지. 신호 추가는 실시간 경로(`LiveScore`)에만.
> - Content-Type 검사를 `application/json; charset=utf-8`도 받도록 완화(preflight 보호는 같음).
> - 실시간 좌석: 처음엔 하나(웹캠과 공유)였으나 `LiveSeats`로 좌석별 점수를 따로 둠(2026-12-11). `/live`는 `{"live":[좌석별 항목]}`(age·webcam·exam·submitted·minute 포함). 응시 클라이언트는 시험 시작 직후 1회, 이후 경과 분이 바뀔 때마다 보냄.
> - SWEEP 변환(2026-12-11 해결): 처음엔 x=점수/100이라 정상 읽기(궤적 8~15점)도 손익분기(x≈0.11)를 넘어 매분 소폭 의심 쪽으로 쌓였다. `ExamSignal.sweepStrength`로 x=max(0, 점수-40)/60(40=SuspicionScorer.CAUTION)으로 바꿈. 정상 범위는 x=0(음의 증거), 손익분기 약 47점, 의심 경계 70점은 x=0.5. 서버 p1·p0는 그대로.
> - 점검: `examguard.suspicion.SelfTest` 21/21(연동 7개 추가), 서버를 띄워 실제 전송 → `/live` 반영 확인.
>
> **구현 현황 (2026-12-11)**: `examguard.bridge` = `SuspicionSink`(인터페이스·설정 읽기) · `NullSink`(기본값) ·
> `HttpSuspicionSink`(비동기 POST, 연결 2초/응답 3초 제한) · `ExamSignal`(신호 1건 + JSON 변환. 설계 때 3개였던 클래스에 1개 추가).
> 켜는 법: `-Dexamguard.signal.url=http://127.0.0.1:8787/exam-signal` 또는 환경 변수 `EXAMGUARD_SIGNAL_URL`.
> 바뀐 기존 코드: `ui.ExamTab`(1분 타이머 + 제출 시 emit, 기존 생성자 유지), `ui.MainFrame`(sink 생성·주입), `run.bat`(컴파일 경로), `SelfTest`(7번 점검).
> `CbtExamFrame`은 건드리지 않았다(§4.2 계획보다 변경 범위가 작아짐). JSON에는 §5.2 형식에 `"final"`(제출 신호 여부)이 추가됐다.
> 가정값: 신호 이름 SWEEP/COPY, 좌석 = 응시자 번호, 표본이 부족하면 SWEEP을 보내지 않음, COPY = AnswerCheck 보고 있으면 1.0.
>
> 이 문서는 **examguard(황성환, CBT 클라이언트)** 와 **동료(김민석)의 `kr.examguard.suspicion` 의심도·감독 시스템**을
> 어떻게 붙일지에 대한 방향을 제시한다. 핵심 원칙은 **두 프로젝트의 현재 구조를 건드리지 않고(비침습),
> 느슨하게 연결**하는 것이다. 지금 examguard는 서버 없이 단독 실행되며, 연동 후에도 **단독 실행이 그대로 유지**되어야 한다.

---

## 1. 목적

B안 = **"examguard가 좌석별 의심 신호를 감독 시스템으로 보낸다."**

- examguard는 **응시 중 클라이언트에서만 얻을 수 있는 증거**(마우스 궤적 기반 녹화 의심, 답안 복제 정황, 워터마크 응시번호)를 만든다.
- 동료 시스템은 **여러 신호를 융합(ScoreEngine)하고, 다좌석 감독 콘솔(DemoServer + supervisor_dashboard.html)로 순위를 보여준다.**
- 따라서 examguard의 역할은 **감독 콘솔을 새로 만드는 것이 아니라, 정해진 형식으로 신호를 "내보내는(emit)" 것**이다.

---

## 2. 두 프로젝트 현황 비교

| 항목 | **examguard** (이 프로젝트) | **kr.examguard.suspicion** (동료) |
|---|---|---|
| 루트 패키지 | `examguard.*` | `kr.examguard.suspicion.*` |
| 빌드 | 순수 `javac`, 외부 라이브러리 없음 | Maven(`pom.xml`), 외부 라이브러리 없음 |
| 성격 | **GUI 응시 클라이언트**(Swing CBT) | **분석 엔진 + HTTP 감독 서버 + 실험** |
| UI | `ui.MainFrame`(응시/대시보드/미리보기 탭) | `supervisor_dashboard.html`(브라우저), `webcam-demo/index.html` |
| 의심 점수 | `analysis.SuspicionScorer` — **마우스 궤적**으로 "녹화 시도 의심"(0~100) | `ScoreEngine` — **다신호 로그우도비 융합**(BLE·웹캠·행동·문항) |
| 신호 종류 | 궤적 규칙: `FastCoverageRule`·`MonotonicSweepRule`·`SteadySpeedRule` | `SignalType`(BLE·TEMPLE·GAZE·LED·FOCUS), `LiveScore.Signal`(웹캠 시연) |
| 답안/문항 | `fingerprint.AnswerCheck` — **답안 복제 탐지**(NumberMark) | `ScoreEngine.observeItem` — **문항 적합도**(라쉬 모형) |
| 워터마크 | `display.Watermark` — 화면에 **불투명 코드 burn**(사람 억제 + 캡처 귀속) | `Watermark` — 유출 사진에서 **줄 이동 판독·명단 대조**(포렌식 복호) |
| 감독 뷰 | `ui.DashboardTab` — **단일 응시자** 실시간 궤적 | `Dashboard`/`DemoServer` — **다좌석(≈300)** 콘솔 |
| 입력 채널 | 마우스/키보드(`TrajectoryRecorder`) | 웹캠(MediaPipe JS), BLE(`ble_scan.py`), HTTP POST `/window` |

### 핵심 관찰 — "겹치는 네 가지"
두 프로젝트에 **같은 개념의 구성요소가 양쪽에 있다.** 그대로 두면 중복·충돌이 생기므로, 연동의 본질은 **겹치는 부분의 역할을 가르는 것**이다.

| 겹치는 것 | examguard | 동료 | 연동 시 정리 방향 |
|---|---|---|---|
| 의심 **스코어러** | 궤적 기반 국소 점수 | 전신호 융합 **마스터** | examguard 점수는 **하나의 입력 신호**로 동료 `ScoreEngine`에 들어간다(마스터는 동료). |
| **워터마크** | 코드 **burn**(생성) | 줄이동 **decode**(판독) | 같은 파이프라인의 양 끝. **인코딩 정합이 필요**(§6). |
| **대시보드** | 단일 좌석(개발/시연용) | 다좌석(**운영 콘솔**) | 운영 콘솔은 동료 것. examguard 탭은 "이 좌석 자기 점검"으로 역할 축소. |
| **문항 분석** | 복제 탐지(정답 재사용) | 능력-난이도 불일치 | 목적이 다르므로 **둘 다 유지**, 각각 별도 신호로 반영. |

---

## 3. 역할 분담 원칙

```
[examguard = 증거 생산 클라이언트]                     [kr.examguard.suspicion = 융합·감독 서버]
  마우스 궤적 ─ SuspicionScorer ─┐                        ┌─ 웹캠(MediaPipe) ─┐
  답안 복제  ─ AnswerCheck      ─┼─ (신호 emit) ─HTTP→      ├─ BLE ─ BleLocalizer ─┼─ ScoreEngine ─ supervisor_dashboard
  감독 플래그 ─ ReviewAdvisor    ─┘                        └─ examguard 신호 ───┘        (좌석 순위·근거)
  워터마크   ─ Watermark(burn) ───────── 유출 사진 ─────→ Watermark(decode) ─ 응시번호 후보
```

- **examguard = 생산자(Producer).** 자기 화면에서만 알 수 있는 증거를 만들어 내보낸다. **판정하지 않는다.**
- **동료 = 소비자·융합자(Consumer).** 모든 좌석의 신호를 모아 순위를 내고 감독관에게 보여준다.
- **워터마크 파이프라인은 점수 시스템과 독립**(동료 설계문서 2장과 동일) — burn은 examguard, decode는 동료.

---

## 4. 비침습 원칙 — examguard 구조를 해치지 않는다

연동 때문에 **기존 패키지(`display`, `model`, `fingerprint`, `exam`, `analysis`, `data`)는 한 줄도 바꾸지 않는 것**을 목표로 한다. 추가는 **얇은 어댑터 한 곳**에만 둔다.

### 4.1 추가하는 것 (신설 패키지 1개)
```
examguard/bridge/
  SuspicionSink.java      // 인터페이스: emit(seat, 신호맵, 플래그) — "신호를 어디론가 보낸다"
  NullSink.java           // 아무 것도 안 함(기본값) → 서버 없이 단독 실행 유지
  HttpSuspicionSink.java  // 동료 DemoServer로 HTTP POST (java.net.http, 외부 libs 불필요)
```
- `SuspicionSink`는 **기존 산출물을 읽기만** 한다: `SuspicionScorer.evaluate(...)`의 `SuspicionReport`, `SessionResult.getReviewFlags()`, `AnswerCheck` 결과.
- **새 계산 로직을 넣지 않는다.** 이미 있는 점수를 형식만 바꿔 내보낸다.

### 4.2 기존 코드에서 바뀌는 최소 지점
- `ui.ExamTab` / `ui.cbt.CbtExamFrame`: 생성자에 **`SuspicionSink`를 선택적으로 주입**(기본 `NullSink`).
  - `sink == NullSink` ⇒ **지금과 100% 동일하게 단독 동작**(서버 없이 실행 가능).
  - 주입 시에만 세션 진행/종료 때 `sink.emit(...)` 호출.
- 그 외 패키지 변경 없음. **빌드 방식(javac)·실행법·SelfTest 영향 없음.**

> 즉, 연동은 "켜고 끌 수 있는 옵션"이며, 끄면 현재 프로젝트 그대로다. **구조를 해치지 않는다는 보장**이 여기서 나온다.

---

## 5. 연동 시임(접점) 설계 — HTTP 신호 계약

두 프로젝트는 **패키지 루트·빌드가 다른 별개 Java 프로그램**이다. 소스를 합치면 양쪽 구조가 깨지므로, **프로세스 간 HTTP**로 느슨하게 잇는다. 동료 `DemoServer`가 이미 `POST /window`(웹캠 신호)·`POST /seat`(좌석 연결) 패턴을 쓰므로 **같은 방식**을 따른다.

### 5.1 신호 매핑 (examguard 산출물 → 동료 신호)

| examguard 산출물 | 의미 | 동료 쪽 반영 제안 |
|---|---|---|
| `SuspicionReport.getTotal()` (0~100) | 궤적 기반 **녹화/훑기 의심** | 신규 **`SWEEP`**(그룹 `BEH`) 1개로 매핑, `x = total/100` |
| `SessionResult.getReviewFlags()` | 창 전환·비정상 조작 등 감독 확인 권장 | 기존 **`FOCUS`**(창 전환·복사) 신호에 반영 |
| `AnswerCheck` 복제 정황 | 답안 재사용/복제 | 신규 **`COPY`**(그룹 `BEH`) 또는 `observeItem` 보강 |
| `Watermark` 불투명 코드 | 좌석↔응시자 식별 | **점수와 별개**, 유출 사진 복호 파이프라인에서 사용(§6) |

> `SWEEP`/`COPY`를 **동료 `SignalType`에 추가할지, 기존 `FOCUS`로 합칠지**는 §8 합의 항목. `ScoreEngine.observe(s, ty, t, x)`의 `x∈[0,1]` 계약에 자연스럽게 맞는다.

### 5.2 제안 JSON 계약 (동료 `/window` 패턴 모방)

examguard가 1분 창(또는 세션 종료)마다 POST:

```
POST http://127.0.0.1:8787/exam-signal
Content-Type: application/json          // 동료 서버가 CORS preflight로 타 사이트 차단
{
  "seat": 7,                            // 1~N, 동료 /seat 번호 체계와 동일
  "t": 42,                             // 경과 분(창 인덱스)
  "signals": { "SWEEP": 0.81, "COPY": 0.0 },   // 각 x∈[0,1]
  "flags": ["문항 3 체류 과다", "창 비활성 2회"]   // 감독 참고(판정 아님)
}
```
- 서버는 각 신호를 `ScoreEngine.observe(seat-1, ty, t, x)`로 넣으면 끝. **동료 엔진의 융합·상한·문맥보정이 그대로 적용**된다.
- 응답은 기존 `/window`처럼 현재 상태 JSON(선택). examguard는 응답을 **무시해도** 된다(응시자 화면에 의심 점수 비표시 — 동료 운영 원칙 6장과 일치).

### 5.3 좌석 번호
- 동료는 좌석(1~N) 기준, examguard는 **응시번호/학생** 기준. **좌석↔응시번호 매핑 테이블**이 한 곳 필요(감독 입실 시 배정). §8 합의 항목.

---

## 6. 워터마크 정합 (중요 결정 포인트)

양쪽에 `Watermark`가 있으나 **인코딩이 다르다.**
- examguard: **불투명 코드를 "텍스트"로** 화면에 대각선 burn (사람 억제 + 스크린샷 귀속). 최근 "옅게+성기게+불투명 코드"로 다듬음.
- 동료: **"줄(line) 위치 이동량"을 인코딩**하고 유출 사진에서 `readShifts`로 복호(명단 대조, z값). 텍스트가 아니라 **줄 간격의 미세 변화**를 읽는다.

두 방식은 **같은 텍스트를 읽는 게 아니다.** 선택지:

| 안 | 내용 | 장점 | 단점 | 추천 |
|---|---|---|---|---|
| **A. 독립 유지** | examguard=텍스트 코드(억제·간이 귀속), 동료=줄이동(포렌식). 서로 다른 유출 채널 담당 | 양쪽 구조 **무변경**, 마감 안전 | 두 워터마크가 화면에 공존(설계로 양립 가능) | **발표 마감(12-15)까지 추천** |
| **B. 인코딩 통일** | examguard 렌더링을 동료 "줄 이동" 방식으로 교체·호출 | 워터마크 하나로 억제+포렌식 | examguard `display` 렌더링을 바꿔야 함(비침습 원칙 위배), 결합도↑, 리스크↑ | 마감 후 고도화 과제 |

> **권장: A안.** "텍스트 코드(사람 억제·즉시 귀속) + 줄이동(사진 포렌식)"을 **상호 보완 채널**로 문서화한다. 발표에서 "두 유출 경로(캡처/촬영)를 각각 다른 워터마크로 덮는다"는 설명이 오히려 강점이 된다.

---

## 7. "현 구조를 해치지 않음" 체크리스트

- [ ] 기존 패키지(`display`/`model`/`fingerprint`/`exam`/`analysis`/`data`) **코드 변경 0**
- [ ] 신규 코드는 `examguard.bridge.*` **한 패키지**에만
- [ ] `SuspicionSink` 기본값 `NullSink` ⇒ **서버 없이 단독 실행 유지**
- [ ] 빌드 방식(javac), 실행법, `SelfTest` **영향 없음**
- [ ] 외부 라이브러리 **추가 없음**(`java.net.http`는 JDK 내장)
- [ ] 의심 점수는 **감독관에게만**, 응시자 화면 비표시(동료 운영 원칙과 일치)
- [ ] examguard는 **판정하지 않음** — 신호만 생산

---

## 8. 적용 순서 (제안)

1. **계약 합의**: 신호 이름(`SWEEP`/`COPY` 신설 vs `FOCUS` 재사용), 엔드포인트(`/exam-signal`), JSON 스키마, 포트(8787), 좌석↔응시번호 매핑. ← *이 문서로 시작*
2. **동료 측**: `DemoServer`에 `POST /exam-signal` 라우트 추가 → `ScoreEngine.observe(...)` 호출. (동료 몫)
3. **examguard 측**: `examguard.bridge` 3개 클래스 추가 + `ExamTab`/`CbtExamFrame`에 선택적 주입.
4. **데모**: examguard 실행 → 궤적 유발 → 동료 `supervisor_dashboard.html`에서 해당 좌석 점수 상승 확인.

---

## 9. 합의가 필요한 열린 항목

- **신호 추가 여부**: 동료 `SignalType`에 `SWEEP`/`COPY`를 더할지, 기존 `FOCUS`에 합칠지. (가정값 p1/p0도 함께 정해야 함)
- **좌석↔응시번호 매핑**의 소유처(감독 입실 배정 화면? 설정 파일?).
- **전송 주기**: 1분 창 단위 push vs 세션 종료 시 일괄.
- **워터마크 정합**: A(독립, 추천) vs B(통일).
- **보안**: DemoServer는 현재 localhost 전용. 여러 PC(좌석)에서 보내려면 네트워크/인증 설계 필요(프로토타입 범위 밖).

---

### 부록 — 참조한 동료 파일
`SignalType`·`Config`(신호·파라미터), `ScoreEngine`(융합·`observe`/`observeItem`/`Evidence`), `LiveScore`(실시간 시연),
`DemoServer`(:8787, `/window`·`/seat`·`/live`·`/dashboard`), `Watermark`(줄이동 복호), `BleLocalizer`,
`docs/design.md`(동료 설계), `results/supervisor_dashboard.html`(감독 콘솔).
