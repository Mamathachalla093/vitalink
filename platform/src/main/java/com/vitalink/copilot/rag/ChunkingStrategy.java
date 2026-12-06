package com.vitalink.copilot.rag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chunking strategies. Chunking is the single biggest lever on RAG quality, so it is a
 * first-class, swappable, testable concept rather than a hidden library default.
 * (LangChain4j's recursive splitter is used by the LangChain4j pipeline for comparison.)
 */
public sealed interface ChunkingStrategy {

    List<Chunk> split(String text);

    String name();

    static ChunkingStrategy of(String name) {
        return switch (name.toUpperCase()) {
            case "FIXED_TOKEN" -> new FixedWindow(1200, 200);
            case "SECTION_AWARE" -> new SectionAware(1200, 200);
            default -> throw new IllegalArgumentException("Unknown chunking strategy " + name);
        };
    }

    /**
     * Sliding window over characters (~4 chars/token → 1200 chars ≈ 300 tokens) with overlap,
     * snapping to the nearest sentence/whitespace boundary so words are never cut in half.
     */
    record FixedWindow(int maxChars, int overlapChars) implements ChunkingStrategy {
        public FixedWindow {
            if (overlapChars >= maxChars) throw new IllegalArgumentException("overlap must be < maxChars");
        }

        public String name() { return "FIXED_TOKEN"; }

        public List<Chunk> split(String text) { return window(text, null, 0); }

        List<Chunk> window(String text, String section, int startIndex) {
            List<Chunk> chunks = new ArrayList<>();
            String clean = text.replaceAll("[ \\t]+", " ").strip();
            int start = 0, index = startIndex;
            while (start < clean.length()) {
                int end = Math.min(start + maxChars, clean.length());
                if (end < clean.length()) end = snapBack(clean, start, end);
                String piece = clean.substring(start, end).strip();
                if (!piece.isEmpty()) chunks.add(new Chunk(piece, section, index++));
                if (end >= clean.length()) break;
                int next = end - overlapChars;
                start = Math.max(next <= start ? end : next, start + 1);
                while (start < clean.length() && !Character.isWhitespace(clean.charAt(start - 1))) start++;
            }
            return chunks;
        }

        private static int snapBack(String s, int start, int end) {
            int min = start + (end - start) / 2;
            for (int i = end; i > min; i--) {
                char c = s.charAt(i - 1);
                if (c == '.' || c == '\n') return i;
            }
            for (int i = end; i > min; i--) if (Character.isWhitespace(s.charAt(i - 1))) return i;
            return end;
        }
    }

    /**
     * Splits on Markdown headings first so a chunk never straddles two topics, and keeps the
     * heading path ("Alarms > Low SpO2") as metadata — retrieved chunks can then be cited
     * precisely and the heading is prepended to the text to improve embedding quality.
     */
    record SectionAware(int maxChars, int overlapChars) implements ChunkingStrategy {
        private static final Pattern HEADING = Pattern.compile("(?m)^(#{1,4})\\s+(.+)$");

        public String name() { return "SECTION_AWARE"; }

        public List<Chunk> split(String text) {
            var window = new FixedWindow(maxChars, overlapChars);
            List<Chunk> out = new ArrayList<>();
            String[] path = new String[5];
            Matcher m = HEADING.matcher(text);
            int lastEnd = 0;
            String currentSection = null;
            while (m.find()) {
                addSection(out, window, text.substring(lastEnd, m.start()), currentSection);
                int level = m.group(1).length();
                path[level] = m.group(2).strip();
                for (int i = level + 1; i < path.length; i++) path[i] = null;
                currentSection = joinPath(path);
                lastEnd = m.end();
            }
            addSection(out, window, text.substring(lastEnd), currentSection);
            return out;
        }

        private static void addSection(List<Chunk> out, FixedWindow window, String body, String section) {
            if (body.isBlank()) return;
            for (Chunk c : window.window(body, section, out.size())) {
                String text = section == null ? c.text() : section + "\n" + c.text();
                out.add(new Chunk(text, section, c.index()));
            }
        }

        private static String joinPath(String[] path) {
            StringBuilder sb = new StringBuilder();
            for (String p : path) if (p != null) sb.append(sb.isEmpty() ? "" : " > ").append(p);
            return sb.toString();
        }
    }
}
