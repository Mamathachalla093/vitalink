package com.vitalink.copilot.rag;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Redacts common HIPAA identifiers from free text before it leaves the trust boundary
 * (prompts to a hosted LLM, logs, traces). Defence in depth: the default deployment runs the
 * model locally via Ollama, but tenants may opt into a hosted model.
 */
public final class PhiRedactor {

    private static final Map<String, Pattern> RULES = new LinkedHashMap<>();
    static {
        RULES.put("[SSN]", Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b"));
        RULES.put("[EMAIL]", Pattern.compile("\\b[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,}\\b"));
        RULES.put("[PHONE]", Pattern.compile("(?<!\\w)(\\+?1[ .-]?)?\\(?\\d{3}\\)?[ .-]\\d{3}[ .-]\\d{4}\\b"));
        RULES.put("[MRN]", Pattern.compile("(?i)\\bMRN[:#\\s]*[A-Z0-9-]{4,}\\b"));
        RULES.put("[DATE]", Pattern.compile("\\b(0?[1-9]|1[0-2])/(0?[1-9]|[12]\\d|3[01])/(19|20)\\d{2}\\b"));
    }

    private PhiRedactor() {}

    public record Result(String text, int redactions) {}

    public static Result redact(String input) {
        if (input == null || input.isEmpty()) return new Result(input, 0);
        String text = input;
        int count = 0;
        for (var rule : RULES.entrySet()) {
            Matcher m = rule.getValue().matcher(text);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                m.appendReplacement(sb, Matcher.quoteReplacement(rule.getKey()));
                count++;
            }
            m.appendTail(sb);
            text = sb.toString();
        }
        return new Result(text, count);
    }
}
