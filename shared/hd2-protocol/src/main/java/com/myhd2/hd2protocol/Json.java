package com.myhd2.hd2protocol;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Single strict recursive-descent JSON parser shared across Objectives, Game, Proxy and core. */
public final class Json {

    public static final class JsonException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        public JsonException(String message) { super(message); }
    }

    private final String src;
    private int pos;
    private int depth;

    private Json(String src, int maxDepth) {
        this.src = src;
        this.maxDepth = maxDepth;
    }

    public static Object parse(String text) {
        return parse(text, 32);
    }

    public static Object parse(String text, int maxDepth) {
        if (text == null) {
            throw new JsonException("input is null");
        }
        String cleaned = text.isEmpty() || text.charAt(0) != '\uFEFF' ? text : text.substring(1);
        Json json = new Json(cleaned, Math.max(1, maxDepth));
        json.skipWhitespace();
        Object value = json.readValue();
        json.skipWhitespace();
        if (json.pos != cleaned.length()) {
            throw new JsonException("trailing content at offset " + json.pos
                    + " (a JSON file holds exactly one document)");
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        return parseObject(text, 8);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text, int maxDepth) {
        Object value = parse(text, maxDepth);
        if (!(value instanceof Map)) {
            throw new JsonException("root must be a JSON object but was " + describe(value));
        }
        return (Map<String, Object>) value;
    }

    public static String describe(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Map) {
            return "an object";
        }
        if (value instanceof List) {
            return "an array";
        }
        if (value instanceof String) {
            return "a string";
        }
        if (value instanceof Boolean) {
            return "a boolean";
        }
        if (value instanceof Number) {
            return "a number";
        }
        return value.getClass().getSimpleName();
    }

    // ------------------------------------------------------------------ reader

    private int maxDepth;

    private Object readValue() {
        if (++depth > maxDepth) throw new JsonException("JSON nesting too deep");
        try {
            return readToken();
        } finally {
            depth--;
        }
    }

    private Object readToken() {
        if (pos >= src.length()) {
            throw new JsonException("unexpected end of input");
        }
        char c = src.charAt(pos);
        switch (c) {
            case '{':
                return readObject();
            case '[':
                return readArray();
            case '"':
                return readString();
            case 't':
                expect("true");
                return Boolean.TRUE;
            case 'f':
                expect("false");
                return Boolean.FALSE;
            case 'n':
                expect("null");
                return null;
            default:
                if (c == '-' || (c >= '0' && c <= '9')) {
                    return readNumber();
                }
                throw new JsonException("unexpected character '" + c + "' at offset " + pos);
        }
    }

    private Map<String, Object> readObject() {
        Map<String, Object> map = new LinkedHashMap<>();
        pos++; // '{'
        skipWhitespace();
        if (peek() == '}') {
            pos++;
            return map;
        }
        while (true) {
            skipWhitespace();
            if (peek() != '"') {
                throw new JsonException("object key must be a string at offset " + pos);
            }
            String key = readString();
            skipWhitespace();
            if (peek() != ':') {
                throw new JsonException("expected ':' after key \"" + key + "\" at offset " + pos);
            }
            pos++;
            skipWhitespace();
            Object value = readValue();
            if (map.containsKey(key)) {
                throw new JsonException("duplicate key \"" + key + "\" - the second one would "
                        + "silently win, which is how a definition ends up half-applied");
            }
            map.put(key, value);
            skipWhitespace();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == '}') {
                pos++;
                return map;
            }
            throw new JsonException("expected ',' or '}' at offset " + pos);
        }
    }

    private List<Object> readArray() {
        List<Object> list = new ArrayList<>();
        pos++; // '['
        skipWhitespace();
        if (peek() == ']') {
            pos++;
            return list;
        }
        while (true) {
            skipWhitespace();
            list.add(readValue());
            skipWhitespace();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == ']') {
                pos++;
                return list;
            }
            throw new JsonException("expected ',' or ']' at offset " + pos);
        }
    }

    private String readString() {
        pos++; // opening quote
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (pos >= src.length()) {
                throw new JsonException("unterminated string starting at offset " + pos);
            }
            char c = src.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c != '\\') {
                if (c < 0x20) {
                    throw new JsonException("raw control character in string at offset "
                            + (pos - 1));
                }
                sb.append(c);
                continue;
            }
            if (pos >= src.length()) {
                throw new JsonException("unterminated escape at offset " + pos);
            }
            char esc = src.charAt(pos++);
            switch (esc) {
                case '"' -> sb.append('"');
                case '\\' -> sb.append('\\');
                case '/' -> sb.append('/');
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (pos + 4 > src.length()) {
                        throw new JsonException("truncated \\u escape at offset " + pos);
                    }
                    String hex = src.substring(pos, pos + 4);
                    try {
                        sb.append((char) Integer.parseInt(hex, 16));
                    } catch (NumberFormatException e) {
                        throw new JsonException("bad \\u escape \"" + hex + "\" at offset " + pos);
                    }
                    pos += 4;
                }
                default -> throw new JsonException("unknown escape \\" + esc + " at offset "
                        + (pos - 1));
            }
        }
    }

    private Number readNumber() {
        int start = pos;
        if (peek() == '-') {
            pos++;
        }
        while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
            pos++;
        }
        boolean fractional = false;
        if (pos < src.length() && src.charAt(pos) == '.') {
            fractional = true;
            pos++;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
        }
        if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
            fractional = true;
            pos++;
            if (pos < src.length() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                pos++;
            }
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
        }
        String text = src.substring(start, pos);
        if (!text.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) {
            throw new JsonException("malformed number at offset " + start);
        }
        try {
            if (fractional) {
                return Double.valueOf(text);
            }
            return Long.valueOf(text);
        } catch (NumberFormatException e) {
            throw new JsonException("malformed number \"" + text + "\" at offset " + start);
        }
    }

    private void expect(String literal) {
        if (!src.startsWith(literal, pos)) {
            throw new JsonException("expected '" + literal + "' at offset " + pos);
        }
        pos += literal.length();
    }

    private char peek() {
        if (pos >= src.length()) {
            throw new JsonException("unexpected end of input");
        }
        return src.charAt(pos);
    }

    private void skipWhitespace() {
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                pos++;
            } else {
                return;
            }
        }
    }

    /** Parses a strict flat JSON object into raw string values (numbers/booleans unquoted). */
    public static Map<String, String> parseFlat(String body) {
        return new FlatReader(body).object();
    }

    private static final class FlatReader {
        private final String body;
        private int at;

        FlatReader(String body) { this.body = body; }

        Map<String, String> object() {
            Map<String, String> fields = new LinkedHashMap<>();
            expect('{');
            if (!take('}')) {
                do {
                    String key = string();
                    expect(':');
                    space();
                    String value = at < body.length() && body.charAt(at) == '"' ? string() : scalar();
                    if (fields.putIfAbsent(key, value) != null) throw invalid();
                } while (take(','));
                expect('}');
            }
            space();
            if (at != body.length()) throw invalid();
            return fields;
        }

        private void space() {
            while (at < body.length() && " \t\r\n".indexOf(body.charAt(at)) >= 0) at++;
        }

        private boolean take(char c) {
            space();
            if (at >= body.length() || body.charAt(at) != c) return false;
            at++;
            return true;
        }

        private void expect(char c) {
            if (!take(c)) throw invalid();
        }

        private String scalar() {
            int start = at;
            while (at < body.length() && ",} \t\r\n".indexOf(body.charAt(at)) < 0) at++;
            String value = body.substring(start, at);
            if (!value.equals("true") && !value.equals("false") && !value.matches("-?(?:0|[1-9][0-9]*)"))
                throw invalid();
            return value;
        }

        private String string() {
            expect('"');
            StringBuilder value = new StringBuilder();
            while (at < body.length()) {
                char ch = body.charAt(at++);
                if (ch == '"') return value.toString();
                if (ch < 0x20) throw invalid();
                if (ch == '\\') {
                    if (at >= body.length()) throw invalid();
                    ch = switch (body.charAt(at++)) {
                        case '"' -> '"';
                        case '/' -> '/';
                        case '\\' -> '\\';
                        case 'b' -> '\b';
                        case 'f' -> '\f';
                        case 'r' -> '\r';
                        case 'n' -> '\n';
                        case 't' -> '\t';
                        case 'u' -> {
                            if (at + 4 > body.length()) throw invalid();
                            String hex = body.substring(at, at + 4);
                            if (!hex.matches("[0-9a-fA-F]{4}")) throw invalid();
                            at += 4;
                            yield (char) Integer.parseInt(hex, 16);
                        }
                        default -> throw invalid();
                    };
                }
                value.append(ch);
            }
            throw invalid();
        }

        private IllegalArgumentException invalid() {
            return new IllegalArgumentException("invalid flat JSON at " + at);
        }
    }

    private static String escape(String in) {
        if (in == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(in.length() + 8);
        for (int i = 0; i < in.length(); i++) {
            char c = in.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }


    /** Builds a flat JSON object from alternating key/value pairs. */
    public static String obj(Object... kv) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < kv.length; i += 2) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(escape(String.valueOf(kv[i]))).append('"').append(':');
            Object v = kv[i + 1];
            if (v instanceof Number || v instanceof Boolean) {
                sb.append(v);
            } else {
                sb.append('"').append(escape(String.valueOf(v))).append('"');
            }
        }
        return sb.append('}').toString();
    }
}
