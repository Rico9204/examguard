package examguard.suspicion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * examguard 응시 클라이언트(examguard.bridge.HttpSuspicionSink)가 보내는 신호 1건을 읽는다.
 *   {"seat":7,"t":3,"signals":{"SWEEP":0.81,"COPY":0.0},"flags":["..."],"final":false}
 * 보내는 쪽 형식은 examguard.bridge.ExamSignal#toJson. 외부 라이브러리 없이 이 형식에 필요한 만큼만 JSON을 읽는다
 * (객체·배열·문자열·숫자·true/false/null). 형식이 틀리면 IllegalArgumentException.
 */
public record ExamSignalMessage(int seat, int t, Map<String, Double> signals, List<String> flags, boolean isFinal) {

    public static ExamSignalMessage parse(String json) {
        Object root = new Parser(json).document();
        if (!(root instanceof Map<?, ?> m)) throw new IllegalArgumentException("JSON 객체가 아닙니다");
        int seat = integer(m.get("seat"), "seat");
        int t = m.containsKey("t") ? integer(m.get("t"), "t") : 0;

        Map<String, Double> signals = new LinkedHashMap<>();
        if (m.get("signals") instanceof Map<?, ?> s) {
            for (Map.Entry<?, ?> e : s.entrySet()) {
                if (!(e.getValue() instanceof Double v)) throw new IllegalArgumentException("신호 값은 숫자여야 합니다: " + e.getKey());
                signals.put((String) e.getKey(), v);
            }
        } else if (m.get("signals") != null) {
            throw new IllegalArgumentException("signals는 객체여야 합니다");
        }

        List<String> flags = new ArrayList<>();
        if (m.get("flags") instanceof List<?> l) {
            for (Object o : l) if (o instanceof String str) flags.add(str);
        }
        return new ExamSignalMessage(seat, t, signals, flags, Boolean.TRUE.equals(m.get("final")));
    }

    private static int integer(Object o, String name) {
        if (!(o instanceof Double d) || d != Math.rint(d)) throw new IllegalArgumentException(name + "는 정수여야 합니다");
        return d.intValue();
    }

    /** 최소 JSON 파서. 숫자는 Double, 객체는 LinkedHashMap, 배열은 ArrayList. */
    private static final class Parser {
        private final String s;
        private int i, depth;

        Parser(String s) { this.s = s; }

        Object document() {
            Object v = value();
            ws();
            if (i != s.length()) throw error("JSON 뒤에 남은 문자가 있습니다");
            return v;
        }

        private Object value() {
            ws();
            if (i >= s.length()) throw error("값이 없습니다");
            char c = s.charAt(i);
            if ((c == '{' || c == '[') && ++depth > 16) throw error("객체·배열이 너무 많습니다"); // 누적 개수 제한(깊은 중첩으로 스택이 넘치는 것 방지)
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            return number();
        }

        private Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; // {
            ws();
            if (peek() == '}') { i++; return m; }
            while (true) {
                ws();
                if (peek() != '"') throw error("키는 문자열이어야 합니다");
                String k = string();
                ws();
                expect(':');
                m.put(k, value());
                ws();
                if (peek() == ',') { i++; continue; }
                expect('}');
                return m;
            }
        }

        private List<Object> array() {
            List<Object> l = new ArrayList<>();
            i++; // [
            ws();
            if (peek() == ']') { i++; return l; }
            while (true) {
                l.add(value());
                ws();
                if (peek() == ',') { i++; continue; }
                expect(']');
                return l;
            }
        }

        private String string() {
            StringBuilder b = new StringBuilder();
            i++; // "
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                if (i >= s.length()) break;
                char e = s.charAt(i++);
                switch (e) {
                    case '"', '\\', '/' -> b.append(e);
                    case 'n' -> b.append('\n');
                    case 'r' -> b.append('\r');
                    case 't' -> b.append('\t');
                    case 'b' -> b.append('\b');
                    case 'f' -> b.append('\f');
                    case 'u' -> {
                        if (i + 4 > s.length()) throw error("잘못된 \\u 이스케이프");
                        b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                    }
                    default -> throw error("잘못된 이스케이프 \\" + e);
                }
            }
            throw error("문자열이 닫히지 않았습니다");
        }

        private Double number() {
            int start = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (start == i) throw error("알 수 없는 값");
            try {
                double d = Double.parseDouble(s.substring(start, i));
                if (Double.isNaN(d) || Double.isInfinite(d)) throw error("숫자가 아닙니다");
                return d;
            } catch (NumberFormatException e) {
                throw error("숫자 형식 오류");
            }
        }

        private void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private char peek() {
            return i < s.length() ? s.charAt(i) : '\0';
        }

        private void expect(char c) {
            if (peek() != c) throw error("'" + c + "'가 필요합니다");
            i++;
        }

        private IllegalArgumentException error(String msg) {
            return new IllegalArgumentException(msg + " (위치 " + i + ")");
        }
    }
}
