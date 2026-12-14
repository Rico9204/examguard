// webcam-demo/detect.test.js — 관자놀이 접촉 기하 단위 테스트. 실행: node webcam-demo/detect.test.js
// 카메라·MediaPipe는 headless로 못 돌리므로, 가짜 랜드마크 좌표로 기하 판정만 검증한다.
const d = require("./detect.js");

let pass = 0, fail = 0;
function check(name, ok) { if (ok) pass++; else fail++; console.log((ok ? "PASS " : "FAIL ") + name); }
function hand(tip, x, y) { const h = []; for (let i = 0; i < 21; i++) h.push({ x: 0, y: 0 }); h[tip] = { x, y }; return h; }

// 가짜 얼굴: 눈 바깥(33,263) 간격 0.20, 귀쪽(234,454)
function face() {
  const lm = []; for (let i = 0; i < 468; i++) lm.push({ x: 0.5, y: 0.5 });
  lm[33] = { x: 0.40, y: 0.50 }; lm[263] = { x: 0.60, y: 0.50 };
  lm[234] = { x: 0.32, y: 0.52 }; lm[454] = { x: 0.68, y: 0.52 };
  return lm;
}
// span=0.20 → r=0.20*0.28=0.056. 좌 중심=lerp((.40,.50),(.32,.52),.5)=(.36,.51), 우 중심=(.64,.51)
const T = d.templeRegions(face());
check("ROI 2개 생성", !!T && T.length === 2);
check("좌 중심 x≈0.36", Math.abs(T[0].x - 0.36) < 1e-9);
check("좌 중심 y≈0.51", Math.abs(T[0].y - 0.51) < 1e-9);
check("반지름≈0.056", Math.abs(T[0].r - 0.056) < 1e-9);
check("랜드마크 없으면 null", d.templeRegions([]) === null);

check("검지가 좌 관자놀이 중심 → 접촉", d.templeContact([hand(8, 0.36, 0.51)], T).contact === true);
check("접촉 쪽 = L", d.templeContact([hand(8, 0.36, 0.51)], T).sides.join() === "L");
check("엄지가 우 관자놀이 → R", d.templeContact([hand(4, 0.64, 0.51)], T).sides.join() === "R");

// 오탐이던 것들이 이제 비접촉
check("턱(중앙 아래) → 비접촉", d.templeContact([hand(8, 0.50, 0.75)], T).contact === false);
check("중앙 뺨 → 비접촉", d.templeContact([hand(8, 0.47, 0.55)], T).contact === false);
check("ROI 경계 밖(0.06>r) → 비접촉", d.templeContact([hand(8, 0.42, 0.51)], T).contact === false);
check("손 없음 → 비접촉", d.templeContact([], T).contact === false);
check("손끝이 추적 안 됨(tip 비지정 좌표 0,0) → 비접촉", d.templeContact([hand(16, 0.36, 0.51)], T).contact === false);

// 안경 유무 판정 ----
// eyeBandRect: 눈 바깥(33,263) 기준 띠. span=0.20, halfH=0.07 → y0=0.43,y1=0.57,x0=0.4,x1=0.6
const bandFace = (() => { const lm = []; for (let i = 0; i < 468; i++) lm.push({ x: 0.5, y: 0.5 }); lm[33] = { x: 0.40, y: 0.50 }; lm[263] = { x: 0.60, y: 0.50 }; return lm; })();
const band = d.eyeBandRect(bandFace);
check("eyeBandRect x0≈0.40", Math.abs(band.x0 - 0.40) < 1e-9);
check("eyeBandRect y0≈0.43", Math.abs(band.y0 - 0.43) < 1e-9);
check("eyeBandRect y1≈0.57", Math.abs(band.y1 - 0.57) < 1e-9);
check("eyeBandRect 랜드마크 없으면 null", d.eyeBandRect([]) === null);

// glassesEdgeScore: 평탄 ROI → 0, 가로 줄무늬(안경테 모사) → 큰 값
const flat = new Array(10 * 10).fill(128);
check("평탄 영역 엣지점수 0", d.glassesEdgeScore(flat, 10, 10) === 0);
const striped = new Array(10 * 10).fill(0);
for (let x = 0; x < 10; x++) { striped[4 * 10 + x] = 255; striped[5 * 10 + x] = 255; } // 4,5행만 밝게
check("가로 줄무늬 엣지점수 > 0.3", d.glassesEdgeScore(striped, 10, 10) > 0.3);
check("h<3이면 0", d.glassesEdgeScore([1, 2], 2, 1) === 0);

// decideGlasses 히스테리시스 (on=0.14, off=0.10 기본)
check("점수 높으면 켜짐(prev=false)", d.decideGlasses(0.20, false) === true);
check("점수 낮으면 꺼짐(prev=true)", d.decideGlasses(0.05, true) === false);
check("중간값은 이전 유지: false→false", d.decideGlasses(0.12, false) === false);
check("중간값은 이전 유지: true→true", d.decideGlasses(0.12, true) === true);

// 얼굴 윤곽선 데이터 유효성
check("FACE_OVAL 링 길이 ≥ 30", Array.isArray(d.FACE_OVAL) && d.FACE_OVAL.length >= 30);
check("FACE_OVAL 인덱스 0~467 정수", d.FACE_OVAL.every(i => Number.isInteger(i) && i >= 0 && i < 468));
check("FACE_OVAL 중복 없음", new Set(d.FACE_OVAL).size === d.FACE_OVAL.length);

console.log(`== ${pass} PASS / ${fail} FAIL`);
process.exit(fail ? 1 : 0);
