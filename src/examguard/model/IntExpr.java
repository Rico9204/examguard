package examguard.model;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 문제 파일의 정답식·조건식을 읽어 계산하는 정수 계산기. 예: {@code a % b}, {@code p*10*(100-d)}, {@code a % b != 0 && b > 4}
 *
 * 지원: 정수, 변수(영문·숫자·_), 괄호, + - * / %(정수 나눗셈·나머지), 단항 -, 비교(== != < <= > >=),
 * 논리(&& || !). 비교·논리의 결과는 참 1, 거짓 0. 조건식은 0이 아니면 참.
 * 우선순위(높은 순): 단항 - ! → * / % → + - → 비교 → && → ||
 */
public final class IntExpr {
    private interface Node {
        int eval(Map<String, Integer> v);
    }

    private final String source;
    private final Node root;
    private final Set<String> variables;

    private IntExpr(String source, Node root, Set<String> variables) {
        this.source = source;
        this.root = root;
        this.variables = Collections.unmodifiableSet(variables);
    }

    /** 식을 읽는다. 문법이 틀리면 IllegalArgumentException (위치 포함). */
    public static IntExpr parse(String source) {
        Parser p = new Parser(source);
        Node n = p.or();
        p.ws();
        if (p.i < source.length()) throw p.error("식이 여기서 끝나야 합니다");
        return new IntExpr(source.trim(), n, p.vars);
    }

    /** 변수 값으로 계산한다. 없는 변수나 0으로 나누기는 ArithmeticException. */
    public int eval(Map<String, Integer> values) {
        return root.eval(values);
    }

    /** 식에 쓰인 변수 이름들 */
    public Set<String> getVariables() {
        return variables;
    }

    @Override
    public String toString() {
        return source;
    }

    private static final class Parser {
        final String s;
        int i;
        final Set<String> vars = new LinkedHashSet<>();

        Parser(String s) { this.s = s; }

        Node or() {
            Node l = and();
            while (take("||")) { Node a = l, b = and(); l = v -> a.eval(v) != 0 || b.eval(v) != 0 ? 1 : 0; }
            return l;
        }

        Node and() {
            Node l = cmp();
            while (take("&&")) { Node a = l, b = cmp(); l = v -> a.eval(v) != 0 && b.eval(v) != 0 ? 1 : 0; }
            return l;
        }

        Node cmp() {
            Node l = add();
            while (true) {
                Node a = l;
                if (take("==")) { Node b = add(); l = v -> a.eval(v) == b.eval(v) ? 1 : 0; }
                else if (take("!=")) { Node b = add(); l = v -> a.eval(v) != b.eval(v) ? 1 : 0; }
                else if (take("<=")) { Node b = add(); l = v -> a.eval(v) <= b.eval(v) ? 1 : 0; }
                else if (take(">=")) { Node b = add(); l = v -> a.eval(v) >= b.eval(v) ? 1 : 0; }
                else if (take("<")) { Node b = add(); l = v -> a.eval(v) < b.eval(v) ? 1 : 0; }
                else if (take(">")) { Node b = add(); l = v -> a.eval(v) > b.eval(v) ? 1 : 0; }
                else return l;
            }
        }

        Node add() {
            Node l = mul();
            while (true) {
                Node a = l;
                if (take("+")) { Node b = mul(); l = v -> a.eval(v) + b.eval(v); }
                else if (peekMinus()) { i++; Node b = mul(); l = v -> a.eval(v) - b.eval(v); }
                else return l;
            }
        }

        Node mul() {
            Node l = unary();
            while (true) {
                Node a = l;
                if (take("*")) { Node b = unary(); l = v -> a.eval(v) * b.eval(v); }
                else if (take("/")) { Node b = unary(); l = v -> a.eval(v) / nonZero(b.eval(v)); }
                else if (take("%")) { Node b = unary(); l = v -> a.eval(v) % nonZero(b.eval(v)); }
                else return l;
            }
        }

        Node unary() {
            ws();
            if (peekMinus()) { i++; Node a = unary(); return v -> -a.eval(v); }
            if (i < s.length() && s.charAt(i) == '!' && !s.startsWith("!=", i)) { i++; Node a = unary(); return v -> a.eval(v) == 0 ? 1 : 0; }
            return primary();
        }

        Node primary() {
            ws();
            if (i >= s.length()) throw error("값이 필요합니다");
            char c = s.charAt(i);
            if (c == '(') {
                i++;
                Node n = or();
                if (!take(")")) throw error("')'가 필요합니다");
                return n;
            }
            if (Character.isDigit(c)) {
                int start = i;
                while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
                try {
                    int n = Integer.parseInt(s.substring(start, i));
                    return v -> n;
                } catch (NumberFormatException e) {
                    throw error("숫자가 너무 큽니다");
                }
            }
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
                String name = s.substring(start, i);
                vars.add(name);
                return v -> {
                    Integer x = v.get(name);
                    if (x == null) throw new ArithmeticException("변수 " + name + "의 값이 없습니다");
                    return x;
                };
            }
            throw error("알 수 없는 문자 '" + c + "'");
        }

        private static int nonZero(int d) {
            if (d == 0) throw new ArithmeticException("0으로 나눌 수 없습니다");
            return d;
        }

        boolean peekMinus() {
            ws();
            return i < s.length() && s.charAt(i) == '-';
        }

        boolean take(String tok) {
            ws();
            if (!s.startsWith(tok, i)) return false;
            // "<"가 "<="의 앞부분, "!"가 "!="의 앞부분처럼 더 긴 연산자를 잘라 먹지 않도록
            if ((tok.equals("<") || tok.equals(">")) && s.startsWith("=", i + 1)) return false;
            i += tok.length();
            return true;
        }

        void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        IllegalArgumentException error(String msg) {
            return new IllegalArgumentException(msg + " (" + (i + 1) + "번째 글자: " + s + ")");
        }
    }
}
