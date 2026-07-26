package com.example.notif.template;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.example.notif.common.Channel;

import org.springframework.stereotype.Component;

/**
 * Substitutes {@code {{variable}}} placeholders.
 *
 * <p>Hand-written rather than delegating to Mustache or Pebble. Templates are authored by tenants, and a
 * full engine would hand them loops, conditionals and property traversal — an evaluation surface that
 * would need sandboxing. This renderer only ever performs a map lookup and a literal substitution.
 *
 * <p>Rules:
 * <ul>
 *   <li>{@code {{name}}}, with whitespace inside the braces tolerated: {@code {{ name }}}</li>
 *   <li>Variable names match {@code [a-zA-Z_][a-zA-Z0-9_.]*}</li>
 *   <li>Any placeholder without a supplied value is an error listing every missing name at once,
 *       rather than silently rendering an empty string into a customer-visible message</li>
 *   <li>{@code {{{{} escapes a literal {@code {{}</li>
 *   <li>Values are HTML-escaped for {@link Channel#EMAIL} and passed through verbatim elsewhere</li>
 * </ul>
 */
@Component
public class TemplateRenderer {

    private static final Pattern VARIABLE_NAME = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_.]*");
    private static final String OPEN = "{{";
    private static final String CLOSE = "}}";

    /**
     * Renders a template body.
     *
     * @throws TemplateVariableException if any placeholder has no supplied value, or a placeholder is
     *                                   malformed or unterminated
     */
    public String render(String template, Map<String, String> variables, Channel channel) {
        if (template == null || template.isEmpty()) {
            return "";
        }

        StringBuilder out = new StringBuilder(template.length());
        Set<String> missing = new LinkedHashSet<>();
        int i = 0;

        while (i < template.length()) {
            int open = template.indexOf(OPEN, i);
            if (open < 0) {
                out.append(template, i, template.length());
                break;
            }

            out.append(template, i, open);

            // "{{{{" is the escape for a literal "{{".
            if (template.startsWith(OPEN + OPEN, open)) {
                out.append(OPEN);
                i = open + 4;
                continue;
            }

            int close = template.indexOf(CLOSE, open + 2);
            if (close < 0) {
                throw new TemplateVariableException(
                        "Unterminated placeholder: '{{' at position %d has no matching '}}'"
                                .formatted(open));
            }

            String name = template.substring(open + 2, close).trim();
            if (!VARIABLE_NAME.matcher(name).matches()) {
                throw new TemplateVariableException(
                        "Invalid placeholder name '%s': expected letters, digits, underscore or dot"
                                .formatted(name));
            }

            String value = variables == null ? null : variables.get(name);
            if (value == null) {
                missing.add(name);
            } else {
                out.append(channel == Channel.EMAIL ? escapeHtml(value) : value);
            }

            i = close + 2;
        }

        if (!missing.isEmpty()) {
            throw TemplateVariableException.missing(missing);
        }
        return out.toString();
    }

    /**
     * Every placeholder name appearing in a template, in order of first appearance.
     *
     * <p>Used at save time to derive {@code requiredVars} when the tenant does not declare them, and by
     * the preview endpoint to report supplied-but-unused variables.
     */
    public Set<String> extractVariables(String template) {
        Set<String> found = new LinkedHashSet<>();
        if (template == null || template.isEmpty()) {
            return found;
        }

        int i = 0;
        while (i < template.length()) {
            int open = template.indexOf(OPEN, i);
            if (open < 0) {
                break;
            }
            if (template.startsWith(OPEN + OPEN, open)) {
                i = open + 4;
                continue;
            }

            int close = template.indexOf(CLOSE, open + 2);
            if (close < 0) {
                throw new TemplateVariableException(
                        "Unterminated placeholder: '{{' at position %d has no matching '}}'"
                                .formatted(open));
            }

            String name = template.substring(open + 2, close).trim();
            if (!VARIABLE_NAME.matcher(name).matches()) {
                throw new TemplateVariableException(
                        "Invalid placeholder name '%s': expected letters, digits, underscore or dot"
                                .formatted(name));
            }
            found.add(name);
            i = close + 2;
        }
        return found;
    }

    private static String escapeHtml(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
