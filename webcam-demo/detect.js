// webcam-demo/detect.js
// 안경테(관자놀이) 접촉 판정 기하. 의존성 없음 — 브라우저(전역 EGDetect)와 node(require) 양쪽에서 쓴다.
//
// 왜 관자놀이 ROI인가: 예전에는 얼굴 박스를 크게 부풀려 손이 그 안에 들어오기만 하면 접촉으로 봤다.
// 턱 괴기·뺨 긁기·머리 넘기기까지 "손-얼굴 접촉"으로 잡혀 안경테 만지기와 구분되지 않았다.
// 여기서는 눈 바깥 꼬리~귀쪽 사이의 작은 원(관자놀이=안경 다리가 걸치는 자리)만 본다.
//
// 좌표는 MediaPipe 정규화 좌표(x,y ∈ [0,1], x는 폭·y는 높이 기준)를 그대로 쓴다.
// 정규화 공간의 원은 실제 화면에선 종횡비만큼 타원이 되는데, 삽입·그리기 양쪽에 같은 정의를 써서 일치시킨다
// (데모용 휴리스틱이라 정밀 측정이 아님).
(function (root) {
  "use strict";

  // MediaPipe FaceLandmarker(468점) 인덱스
  var IDX = {
    eyeOuterL: 33, eyeOuterR: 263, // 눈 바깥 꼬리
    earSideL: 234, earSideR: 454   // 얼굴 실루엣 귀쪽
  };
  // 관자놀이를 만지는 손가락 끝: 엄지(4)·검지(8)·중지(12)
  var TOUCH_TIPS = [4, 8, 12];

  // 얼굴 윤곽선(MediaPipe FACEMESH_FACE_OVAL) — 이 순서로 이으면 얼굴 테두리가 된다.
  // 사각형 박스보다 얼굴 형태를 알아보기 쉽다(그리기용).
  var FACE_OVAL = [
    10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
    397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
    172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109
  ];

  function dist(ax, ay, bx, by) { return Math.hypot(ax - bx, ay - by); }
  function lerp(a, b, t) { return { x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t }; }

  // 좌/우 관자놀이 ROI(원). 중심 = 눈 바깥꼬리~귀쪽 보간, 반지름 = 두 눈 바깥 간격 비례(스케일 보정).
  // opts.center(0~1, 기본 0.5): 눈→귀 보간 위치. opts.radius(기본 0.28): 눈 간격 대비 반지름.
  function templeRegions(faceLm, opts) {
    opts = opts || {};
    var t = opts.center != null ? opts.center : 0.5;
    var k = opts.radius != null ? opts.radius : 0.28;
    var oL = faceLm[IDX.eyeOuterL], oR = faceLm[IDX.eyeOuterR];
    var eL = faceLm[IDX.earSideL], eR = faceLm[IDX.earSideR];
    if (!oL || !oR || !eL || !eR) return null;
    var r = dist(oL.x, oL.y, oR.x, oR.y) * k;
    var cL = lerp(oL, eL, t), cR = lerp(oR, eR, t);
    return [{ x: cL.x, y: cL.y, r: r, side: "L" }, { x: cR.x, y: cR.y, r: r, side: "R" }];
  }

  // 점이 든 관자놀이 쪽("L"/"R"), 아니면 null.
  function templeHit(px, py, temples) {
    if (!temples) return null;
    for (var i = 0; i < temples.length; i++) {
      if (dist(px, py, temples[i].x, temples[i].y) <= temples[i].r) return temples[i].side;
    }
    return null;
  }

  // 여러 손의 지정 손끝 중 하나라도 관자놀이 ROI에 들면 접촉. { contact, sides:["L"|"R"...] }.
  function templeContact(hands, temples, tips) {
    tips = tips || TOUCH_TIPS;
    var sides = {};
    if (hands && temples) {
      for (var h = 0; h < hands.length; h++) {
        for (var j = 0; j < tips.length; j++) {
          var p = hands[h][tips[j]];
          if (!p) continue;
          var s = templeHit(p.x, p.y, temples);
          if (s) sides[s] = true;
        }
      }
    }
    return { contact: Object.keys(sides).length > 0, sides: Object.keys(sides) };
  }

  var api = {
    IDX: IDX, TOUCH_TIPS: TOUCH_TIPS, FACE_OVAL: FACE_OVAL,
    dist: dist, lerp: lerp,
    templeRegions: templeRegions, templeHit: templeHit, templeContact: templeContact
  };
  root.EGDetect = api;
  if (typeof module !== "undefined" && module.exports) module.exports = api;
})(typeof globalThis !== "undefined" ? globalThis : this);
