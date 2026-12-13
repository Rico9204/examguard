#!/bin/sh
# 컴파일 후 실행 (macOS / Linux)
#   ./run.sh              응시 클라이언트 (서버 없이 단독)
#   ./run.sh linked       감독 서버로 신호를 보내는 응시 클라이언트 (먼저 ./run.sh supervisor)
#   ./run.sh supervisor   감독 서버: 웹캠 시연 http://localhost:8787/  감독관 화면 /dashboard
#   ./run.sh leak         유출 사진 추적 http://localhost:8788/
#   ./run.sh selftest     자체 점검 (응시 클라이언트 + 감독 서버)
cd "$(dirname "$0")" || exit 1
rm -rf out && mkdir -p out
javac -encoding UTF-8 -d out $(find src -name "*.java") || exit 1
cp src/examguard/suspicion/*.html out/examguard/suspicion/

OPTS="-Dfile.encoding=UTF-8"
case "$1" in
  linked)     exec java $OPTS -Dexamguard.signal.url=http://127.0.0.1:8787/exam-signal -cp out examguard.Main ;;
  supervisor) exec java $OPTS -cp out examguard.suspicion.DemoServer ;;
  leak)       exec java $OPTS -cp out examguard.suspicion.LeakServer ;;
  selftest)   java $OPTS -cp out examguard.SelfTest && exec java $OPTS -cp out examguard.suspicion.SelfTest ;;
  *)          exec java $OPTS -cp out examguard.Main ;;
esac
