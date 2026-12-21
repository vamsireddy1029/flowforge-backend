package com.flowforge.engine;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Replaces {{path.to.value}} placeholders in step configs using the run variables.
 * A string that is exactly one placeholder keeps the value's type (number, object...);
 * placeholders inside longer text are converted to text. Unknown paths resolve to an empty string.
 */
@Component
public class TemplateResolver {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([^{}]+?)\\s*}}");

    @SuppressWarnings("unchecked")
    public Map<String, Object> resolve(Map<String, Object> config, Map<String, Object> variables) {
        return (Map<String, Object>) resolveValue(config, variables);
    }

    @SuppressWarnings("unchecked")
    private Object resolveValue(Object value, Map<String, Object> vars) {
        if (value instanceof String s) {
            return resolveString(s, vars);
        }
        if (value instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            ((Map<String, Object>) m).forEach((k, v) -> out.put(k, resolveValue(v, vars)));
            return out;
        }
        if (value instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            l.forEach(v -> out.add(resolveValue(v, vars)));
            return out;
        }
        return value;
    }

    private Object resolveString(String text, Map<String, Object> vars) {
        Matcher whole = PLACEHOLDER.matcher(text.trim());
        if (whole.matches()) {
            Object v = lookup(whole.group(1), vars);
            return v == null ? "" : v;
        }
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            Object v = lookup(m.group(1), vars);
            m.appendReplacement(sb, Matcher.quoteReplacement(v == null ? "" : String.valueOf(v)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Walks maps by key and lists by index. */
    Object lookup(String path, Map<String, Object> vars) {
        Object current = vars;
        for (String part : path.split("\\.")) {
            if (current instanceof Map<?, ?> m) {
                current = m.get(part.trim());
            } else if (current instanceof List<?> l) {
                try {
                    current = l.get(Integer.parseInt(part.trim()));
                } catch (NumberFormatException | IndexOutOfBoundsException e) {
                    return null;
                }
            } else {
                return null;
            }
            if (current == null) {
                return null;
            }
        }
        return current;
    }
}
