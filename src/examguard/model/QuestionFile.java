package examguard.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 문제 파일(.txt, UTF-8)을 읽는다. 코드를 몰라도 메모장으로 문제를 추가할 수 있게 하려는 것.
 *
 * <pre>
 * # '#'로 시작하는 줄은 설명(무시)
 * [설정]
 * 영역별 문항 수: 2          (선택. 영역마다 몇 문항씩 낼지(모두 같은 문항), 0이나 생략 = 전부)
 *
 * [Q1]                       문항 ID (파일 전체에서 겹치면 안 됨)
 * 영역: 수리
 * 유형: 숫자                  숫자 | 객관식
 * 배점: 15
 * 예상시간: 60               (선택, 초. 기본 60)
 * 문제: 한 반 학생 31명이 6명씩 조를 이룰 때,
 *   조에 들어가지 못하는 학생 수를 구하시오.     ← 키가 없는 줄은 앞 줄에 이어 붙음(공백 하나)
 * 정답: 1                    (숫자 유형) 정수
 *
 * [Q3]
 * 영역: 자바
 * 유형: 객관식
 * 배점: 15
 * 문제: 부모 클래스의 메서드를 자식 클래스에서 다시 정의하는 것은?
 * 정답: 오버라이딩            (객관식) 보기 순서는 문항마다 정해져 모두 같다
 * 오답: 오버로딩              (1~4개)
 * 오답: 캡슐화
 * </pre>
 *
 * 틀린 곳은 모두 모아 "파일:줄 — 내용"으로 알려 준다({@link Errors}).
 */
public final class QuestionFile {
    /** 정답식·조건은 없앤 키지만, 예전 파일에서 알아보고 안내하려고 키로 남겨 둔다 */
    private static final List<String> KEYS = Arrays.asList(
            "영역", "유형", "배점", "예상시간", "문제", "정답식", "조건", "정답", "오답",
            "영역별 문항 수", "시험 시간", "만점");

    /** 파일에서 읽은 문항과 설정 */
    public static final class Result {
        public final List<Question> questions = new ArrayList<>();
        /** [설정]의 영역별 문항 수 (없으면 -1) */
        public int questionsPerCategory = -1;
        /** [설정]의 시험 시간(분) (없으면 -1) */
        public int examMinutes = -1;
        /** [설정]의 만점 = 출제 문항 배점 합계의 기대값 (없으면 -1) */
        public int maxScore = -1;
    }

    /** 문제 파일 오류 모음 */
    public static final class Errors extends Exception {
        private final List<String> messages;

        Errors(List<String> messages) {
            super(String.join("\n", messages));
            this.messages = messages;
        }

        public List<String> getMessages() {
            return messages;
        }
    }

    private QuestionFile() {}

    /** 여러 파일을 차례로 읽는다. ID는 파일 전체에서 겹치면 안 된다. */
    public static Result read(List<Path> files) throws IOException, Errors {
        Result result = new Result();
        List<String> errors = new ArrayList<>();
        Map<String, String> seenIds = new HashMap<>();
        for (Path f : files) {
            List<String> lines = Files.readAllLines(f, StandardCharsets.UTF_8);
            parse(f.getFileName().toString(), lines, result, seenIds, errors);
        }
        if (!errors.isEmpty()) throw new Errors(errors);
        return result;
    }

    /** 문자열로 바로 읽기 (점검용) */
    public static Result parse(String name, String text) throws Errors {
        Result result = new Result();
        List<String> errors = new ArrayList<>();
        parse(name, Arrays.asList(text.split("\r?\n", -1)), result, new HashMap<>(), errors);
        if (!errors.isEmpty()) throw new Errors(errors);
        return result;
    }

    /** 한 블록([ID] 아래 줄들)의 키 → (값, 줄 번호) */
    private static final class Block {
        final String id;
        final int line;
        final Map<String, List<String>> values = new LinkedHashMap<>();
        final Map<String, Integer> lineOf = new HashMap<>();
        String lastKey;

        Block(String id, int line) {
            this.id = id;
            this.line = line;
        }

        void put(String key, String value, int lineNo) {
            values.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
            lineOf.putIfAbsent(key, lineNo);
            lastKey = key;
        }

        void append(String text) {
            List<String> l = values.get(lastKey);
            l.set(l.size() - 1, (l.get(l.size() - 1) + " " + text).trim());
        }

        /** '|' 줄: 줄바꿈과 들여쓰기를 그대로 살려 붙인다(코드). 앞 공백은 줄바꿈 때 사라지지 않게 NBSP로 바꾼다. */
        void appendLine(String text) {
            int indent = 0;
            while (indent < text.length() && text.charAt(indent) == ' ') indent++;
            String kept = " ".repeat(indent) + text.substring(indent);
            List<String> l = values.get(lastKey);
            String prev = l.get(l.size() - 1);
            l.set(l.size() - 1, prev.isEmpty() ? kept : prev + "\n" + kept);
        }

        String one(String key) {
            List<String> l = values.get(key);
            return l == null ? null : l.get(0);
        }

        List<String> all(String key) {
            return values.getOrDefault(key, new ArrayList<>());
        }
    }

    private static void parse(String file, List<String> lines, Result result, Map<String, String> seenIds,
                              List<String> errors) {
        List<Block> blocks = new ArrayList<>();
        Block cur = null;
        for (int n = 0; n < lines.size(); n++) {
            String raw = lines.get(n);
            if (n == 0 && raw.startsWith("﻿")) raw = raw.substring(1); // 메모장 UTF-8 BOM
            String line = raw.trim();
            int lineNo = n + 1;
            if (line.startsWith("|")) { // 코드 줄: '|' 뒤 공백 하나는 구분용, 나머지 들여쓰기는 살린다
                String code = line.substring(1);
                if (code.startsWith(" ")) code = code.substring(1);
                if (cur != null && cur.lastKey != null) cur.appendLine(code.replaceAll("\\s+$", ""));
                else errors.add(at(file, lineNo, "'|' 줄은 '문제:' 같은 키 줄 다음에 와야 합니다"));
                continue;
            }
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[") && line.endsWith("]")) {
                cur = new Block(line.substring(1, line.length() - 1).trim(), lineNo);
                blocks.add(cur);
                continue;
            }
            String key = keyOf(line);
            if (cur == null) {
                errors.add(at(file, lineNo, "첫 문항 [ID] 줄보다 앞에 내용이 있습니다: " + line));
            } else if (key != null) {
                if (cur.values.containsKey(key) && !key.equals("조건") && !key.equals("오답")) {
                    errors.add(at(file, lineNo, "'" + key + "'가 한 문항에 두 번 있습니다"));
                }
                cur.put(key, line.substring(line.indexOf(':') + 1).trim(), lineNo);
            } else if (cur.lastKey != null) {
                cur.append(line);
            } else {
                errors.add(at(file, lineNo, "모르는 줄입니다 ('키: 값' 형식이어야 함): " + line));
            }
        }
        for (Block b : blocks) {
            if (b.id.equals("설정")) settings(file, b, result, errors);
            else question(file, b, result, seenIds, errors);
        }
    }

    /** "키: 값" 줄이면 키, 아니면 null. 키가 아닌 말로 시작해 ':'가 들어간 문장은 이어지는 줄로 본다. */
    private static String keyOf(String line) {
        int c = line.indexOf(':');
        if (c < 0) return null;
        String k = line.substring(0, c).trim();
        return KEYS.contains(k) ? k : null;
    }

    private static void settings(String file, Block b, Result result, List<String> errors) {
        result.questionsPerCategory = setting(file, b, "영역별 문항 수", 0, result.questionsPerCategory, errors);
        result.examMinutes = setting(file, b, "시험 시간", 1, result.examMinutes, errors);
        result.maxScore = setting(file, b, "만점", 1, result.maxScore, errors);
    }

    /** [설정]의 정수 값 하나. 없으면 기존 값 그대로, min보다 작거나 숫자가 아니면 오류. */
    private static int setting(String file, Block b, String key, int min, int current, List<String> errors) {
        String s = b.one(key);
        if (s == null) return current;
        Integer v = positiveOrZero(s);
        if (v == null || v < min) {
            errors.add(at(file, b.lineOf.get(key), key + "은(는) " + min + " 이상의 정수여야 합니다: " + s));
            return current;
        }
        return v;
    }

    private static void question(String file, Block b, Result result, Map<String, String> seenIds, List<String> errors) {
        int before = errors.size();
        String where = file + ":" + b.line;
        if (b.id.isEmpty() || !b.id.matches("[\\p{L}\\p{N}_-]+")) {
            errors.add(at(file, b.line, "문항 ID는 글자·숫자·_·-만 쓸 수 있습니다: [" + b.id + "]"));
        } else if (seenIds.containsKey(b.id)) {
            errors.add(at(file, b.line, "문항 ID [" + b.id + "]가 이미 " + seenIds.get(b.id) + "에 있습니다"));
        } else {
            seenIds.put(b.id, where);
        }

        String type = required(file, b, "유형", errors);
        String text = required(file, b, "문제", errors);
        String pointsText = required(file, b, "배점", errors);
        String category = required(file, b, "영역", errors);
        Integer points = pointsText == null ? null : positiveOrZero(pointsText);
        if (pointsText != null && (points == null || points == 0)) {
            errors.add(at(file, b.lineOf.get("배점"), "배점은 1 이상의 정수여야 합니다: " + pointsText));
        }
        Integer seconds = 60;
        if (b.one("예상시간") != null) {
            seconds = positiveOrZero(b.one("예상시간"));
            if (seconds == null || seconds == 0) {
                errors.add(at(file, b.lineOf.get("예상시간"), "예상시간은 1 이상의 정수(초)여야 합니다: " + b.one("예상시간")));
            }
        }

        // 예전 숫자 변수 문법 ({{a:21-39}}, 정답식, 조건)은 2026-12-14에 없앴다: 문제는 은행에서 응시자마다 다르게 뽑는다
        if (text != null && text.contains("{{")) {
            errors.add(at(file, b.lineOf.get("문제"), "{{...}} 숫자 변수는 더 이상 쓰지 않습니다. 숫자를 직접 적고 '정답:'에 답을 쓰세요"));
        }
        for (String old : new String[]{"정답식", "조건"}) {
            if (b.values.containsKey(old)) {
                errors.add(at(file, b.lineOf.get(old), "'" + old + ":'은 더 이상 쓰지 않습니다. 숫자 문항은 '정답: 42'처럼 답을 적으세요"));
            }
        }

        Question q = null;
        if ("숫자".equals(type)) {
            if (b.values.containsKey("오답")) {
                errors.add(at(file, b.lineOf.get("오답"), "숫자 유형에는 '오답:'을 쓰지 않습니다"));
            }
            String answerText = required(file, b, "정답", errors);
            Integer answer = null;
            if (answerText != null) {
                try {
                    answer = Integer.parseInt(QuestionVariant.normalize(answerText));
                } catch (NumberFormatException e) {
                    errors.add(at(file, b.lineOf.get("정답"), "숫자 유형의 정답은 정수여야 합니다: " + answerText));
                }
            }
            if (answer != null && text != null && points != null) {
                q = new NumericQuestion(b.id, text, points, answer);
            }
        } else if ("객관식".equals(type)) {
            String correct = required(file, b, "정답", errors);
            List<String> wrong = b.all("오답");
            if (wrong.isEmpty() || wrong.size() > 4) {
                errors.add(at(file, b.line, "[" + b.id + "] 오답은 1~4개여야 합니다 (지금 " + wrong.size() + "개)"));
            }
            if (correct != null && wrong.contains(correct)) {
                errors.add(at(file, b.lineOf.get("오답"), "오답 중에 정답과 같은 보기가 있습니다: " + correct));
            }
            if (correct != null && text != null && points != null) {
                q = new MultipleChoiceQuestion(b.id, text, points, correct, wrong.toArray(new String[0]));
            }
        } else if (type != null) {
            errors.add(at(file, b.lineOf.get("유형"), "유형은 '숫자' 또는 '객관식'이어야 합니다: " + type));
        }

        if (q == null || errors.size() != before) return;
        q.withCategory(category).withExpectedSeconds(seconds);
        result.questions.add(q);
    }

    private static String required(String file, Block b, String key, List<String> errors) {
        String v = b.one(key);
        if (v == null || v.isEmpty()) {
            errors.add(at(file, b.line, "[" + b.id + "] '" + key + ":' 줄이 필요합니다"));
            return null;
        }
        return v;
    }

    private static Integer positiveOrZero(String s) {
        try {
            int v = Integer.parseInt(s.trim());
            return v < 0 ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String at(String file, int line, String msg) {
        return file + ":" + line + " — " + msg;
    }
}
