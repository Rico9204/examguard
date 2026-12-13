#!/bin/sh
# 컴파일 후 실행 (macOS / Linux)
#   ./run.sh              시연: 수험자 화면으로 시작, 버튼으로 감독관 화면과 오감 (감독 서버 내장)
#   ./run.sh student      수험자 PC: 수험자 화면만 (감독관 PC 서버로 신호 전송)
#   ./run.sh admin        감독관 PC: 감독관 화면만 + 감독 서버 + 웹캠
#   ./run.sh linked       student와 같음 (예전 안내용)
#   ./run.sh supervisor   감독 서버만 (창 없음): 웹캠 시연 http://localhost:8787/  감독관 화면 /dashboard
#   ./run.sh leak         유출 사진 추적 http://localhost:8788/
#   ./run.sh selftest     자체 점검 (응시 클라이언트 + 감독 서버)
cd "$(dirname "$0")" || exit 1
rm -rf out && mkdir -p out
javac -encoding UTF-8 -d out $(find src -name "*.java") || exit 1
cp src/examguard/suspicion/*.html out/examguard/suspicion/

OPTS="-Dfile.encoding=UTF-8"
case "$1" in
  student|linked) exec java $OPTS -cp out examguard.Main student ;;
  admin)      exec java $OPTS -cp out examguard.Main admin ;;
  supervisor) exec java $OPTS -cp out examguard.suspicion.DemoServer ;;
  leak)       exec java $OPTS -cp out examguard.suspicion.LeakServer ;;
  selftest)   java $OPTS -cp out examguard.SelfTest && exec java $OPTS -cp out examguard.suspicion.SelfTest ;;
  *)          exec java $OPTS -cp out examguard.Main ;;
esac
