package examguard.model;

import examguard.fingerprint.NumericLayer;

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
import java.util.Random;
import java.util.regex.Matcher;

/**
 * 문제 파일(.txt, UTF-8)을 읽는다. 코드를 몰라도 메모장으로 문제를 추가할 수 있게 하려는 것.
 *
 * <pre>
 * # '#'로 시작하는 줄은 설명(무시)
 * [설정]
 * 영역별 문항 수: 2          (선택. 영역마다 몇 문항씩 낼지, 0이나 생략 = 전부)
 *
 * [Q1]                       문항 ID (파일 전체에서 겹치면 안 됨)
 * 영역: 수리
 * 유형: 숫자                  숫자 | 객관식
 * 배점: 15
 * 예상시간: 60               (선택, 초. 기본 60)
 * 문제: 한 반 학생 {{a:21-39}}명이 {{b:4-9}}명씩 조를 이룰 때,
 *   조에 들어가지 못하는 학생 수를 구하시오.     ← 키가 없는 줄은 앞 줄에 이어 붙음(공백 하나)
 * 정답식: a % b              (숫자 유형) 변수와 + - * / % ( )
 * 조건: a % b != 0           (선택, 여러 줄 가능) 학생별 숫자가 이 조건을 만족할 때까지 다시 뽑음
 *
 * [Q3]
 * 영역: 자바
 * 유형: 객관식
 * 배점: 15
 * 문제: 부모 클래스의 메서드를 자식 클래스에서 다시 정의하는 것은?
 * 정답: 오버라이딩            (객관식) 보기 순서는 학생마다 섞인다
 * 오답: 오버로딩              (1~4개)
 * 오답: 캡슐화
 * </pre>
 *
 * 틀린 곳은 모두 모아 "파일:줄 — 내용"으로 알려 준다({@link Errors}).
 */
public final class QuestionFile {
    private static final List<String> KEYS = Arrays.asList(
            "영역", "유형", "배점", "예상시간", "문제", "그림", "정답식", "조건", "정답", "오답",
            "영역별 문항 수", "시험 시간", "만점");
    /** 숫자 문항 검사 때 무작위로 뽑아 볼 횟수 (0으로 나누기, 만족할 수 없는 조건 찾기) */
    private static final int PROBES = 300;
    /** 문제 그림을 두는 폴더 (문제 파일 폴더 아래) */
    public static final String IMAGE_FOLDER = "그림";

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
            parse(f.getFileName().toString(), f.toAbsolutePath().getParent(), lines, result, seenIds, errors);
        }
        if (!errors.isEmpty()) throw new Errors(errors);
        return result;
    }

    /** 문자열로 바로 읽기 (점검용) */
    public static Result parse(String name, String text) throws Errors {
        Result result = new Result();
        List<String> errors = new ArrayList<>();
        parse(name, null, Arrays.asList(text.split("\r?\n", -1)), result, new HashMap<>(), errors);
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

    private static void parse(String file, Path folder, List<String> lines, Result result, Map<String, String> seenIds,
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
            else question(file, folder, b, result, seenIds, errors);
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

    private static void question(String file, Path folder, Block b, Result result, Map<String, String> seenIds, List<String> errors) {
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

        // 문제 속 {{x:lo-hi}} 변수
        Map<String, int[]> ranges = new LinkedHashMap<>();
        if (text != null) {
            Matcher m = NumericLayer.PATTERN.matcher(text);
            while (m.find()) {
                int lo = Integer.parseInt(m.group(2)), hi = Integer.parseInt(m.group(3));
                if (lo > hi) errors.add(at(file, b.lineOf.get("문제"), "변수 " + m.group(1) + "의 범위가 거꾸로입니다: " + lo + "-" + hi));
                if (ranges.put(m.group(1), new int[]{lo, hi}) != null) {
                    errors.add(at(file, b.lineOf.get("문제"), "변수 " + m.group(1) + "가 두 번 나옵니다"));
                }
            }
            if (text.contains("{{") && ranges.isEmpty()) {
                errors.add(at(file, b.lineOf.get("문제"), "{{...}} 형식이 틀렸습니다. {{이름:최소-최대}} 예: {{a:21-39}}"));
            }
        }

        List<IntExpr> conditions = new ArrayList<>();
        for (String c : b.all("조건")) {
            IntExpr e = expr(file, b.lineOf.get("조건"), "조건", c, ranges, errors);
            if (e != null) conditions.add(e);
        }

        Question q = null;
        if ("숫자".equals(type)) {
            if (b.values.containsKey("정답") || b.values.containsKey("오답")) {
                errors.add(at(file, b.line, "숫자 유형에는 '정답:'/'오답:' 대신 '정답식:'을 씁니다"));
            }
            String formulaText = required(file, b, "정답식", errors);
            IntExpr formula = formulaText == null ? null : expr(file, b.lineOf.get("정답식"), "정답식", formulaText, ranges, errors);
            if (formula != null && errors.size() == before) {
                String problem = probe(formula, conditions, ranges);
                if (problem != null) errors.add(at(file, b.line, "[" + b.id + "] " + problem));
            }
            if (formula != null && text != null && points != null) {
                q = new NumericQuestion(b.id, text, points, formula::eval);
            }
        } else if ("객관식".equals(type)) {
            if (b.values.containsKey("정답식")) errors.add(at(file, b.lineOf.get("정답식"), "객관식에는 '정답식:' 대신 '정답:'과 '오답:'을 씁니다"));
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

        java.awt.image.BufferedImage image = null;
        String picture = b.one("그림");
        if (picture != null && picture.contains("\n")) {
            errors.add(at(file, b.lineOf.get("그림"), "그림: 줄 바로 아래에 '|' 코드 줄이나 이어지는 줄을 둘 수 없습니다. 코드는 문제: 아래, 그림: 앞에 두세요"));
        } else if (picture != null) {
            Path base = folder != null ? folder : java.nio.file.Paths.get(QuestionBank.FOLDER);
            Path p;
            try {
                p = base.resolve(IMAGE_FOLDER).resolve(picture.trim());
            } catch (java.nio.file.InvalidPathException e) {
                p = null;
                errors.add(at(file, b.lineOf.get("그림"), "그림 파일 이름에 쓸 수 없는 글자가 있습니다: " + picture.trim()));
            }
            if (p != null) try {
                image = Files.isRegularFile(p) ? javax.imageio.ImageIO.read(p.toFile()) : null;
                if (image == null) errors.add(at(file, b.lineOf.get("그림"), "그림 파일이 없거나 읽을 수 없습니다 (png·jpg를 " + IMAGE_FOLDER + " 폴더에): " + p));
            } catch (IOException e) {
                errors.add(at(file, b.lineOf.get("그림"), "그림 파일을 읽지 못했습니다: " + p + " (" + e.getMessage() + ")"));
            }
        }

        if (q == null || errors.size() != before) return;
        q.withCategory(category).withExpectedSeconds(seconds).withImage(image);
        if (!conditions.isEmpty()) q.withConstraint(v -> holds(conditions, v));
        result.questions.add(q);
    }

    private static boolean holds(List<IntExpr> conditions, Map<String, Integer> v) {
        try {
            for (IntExpr c : conditions) if (c.eval(v) == 0) return false;
            return true;
        } catch (ArithmeticException e) {
            return false; // 0으로 나누기 등은 "조건 불만족"으로 보고 다시 뽑는다
        }
    }

    /** 무작위 숫자로 미리 풀어 본다: 조건을 만족하는 숫자가 나오는지, 정답식이 0으로 나누지 않는지 */
    private static String probe(IntExpr formula, List<IntExpr> conditions, Map<String, int[]> ranges) {
        Random rnd = new Random(42);
        int accepted = 0;
        for (int k = 0; k < PROBES; k++) {
            Map<String, Integer> v = new HashMap<>();
            for (Map.Entry<String, int[]> e : ranges.entrySet()) {
                int[] r = e.getValue();
                v.put(e.getKey(), r[0] + rnd.nextInt(r[1] - r[0] + 1));
            }
            if (!holds(conditions, v)) continue;
            accepted++;
            try {
                formula.eval(v);
            } catch (ArithmeticException ex) {
                return "정답식을 계산할 수 없는 숫자가 나옵니다 (" + ex.getMessage() + ", 예: " + v + "). 조건으로 걸러 주세요";
            }
        }
        if (accepted == 0) return "조건을 만족하는 숫자를 " + PROBES + "번 뽑아도 찾지 못했습니다. 범위나 조건을 확인하세요";
        return null;
    }

    private static IntExpr expr(String file, int lineNo, String key, String text, Map<String, int[]> ranges, List<String> errors) {
        try {
            IntExpr e = IntExpr.parse(text);
            for (String var : e.getVariables()) {
                if (!ranges.containsKey(var)) {
                    errors.add(at(file, lineNo, key + "에 쓴 변수 " + var + "가 문제에 없습니다 (문제에 {{" + var + ":최소-최대}} 필요)"));
                }
            }
            return e;
        } catch (IllegalArgumentException ex) {
            errors.add(at(file, lineNo, key + " 식이 틀렸습니다: " + ex.getMessage()));
            return null;
        }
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
