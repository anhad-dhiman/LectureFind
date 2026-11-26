package ca.kpu.lecturefind.ingest;

import java.util.regex.Pattern;

/**
 * Cleans raw text extracted from a PDF page before it is stored and indexed.
 *
 * PDF extraction leaves artifacts: words hyphenated across line breaks
 * ("high-\ntech"), bullet glyphs, curly quotes and runs of layout whitespace.
 */
public final class TextCleaner {

    // "infor-\n   mation" -> "information" (only when both sides are lowercase letters)
    private static final Pattern HYPHEN_BREAK = Pattern.compile("(\\p{Ll})-\\s*\\n\\s*(\\p{Ll})");
    private static final Pattern BULLETS = Pattern.compile("[\\u25CF\\u25AA\\u25A0\\u2022\\u25E6\\u25CB\\u2023\\u2043\\u27A2\\uF0B7\\uF0A7\\uF0D8]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private TextCleaner() {
    }

    public static String clean(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String text = raw
                .replace('‘', '\'').replace('’', '\'')
                .replace('“', '"').replace('”', '"')
                .replace('–', '-').replace('—', '-')
                .replace(' ', ' ');
        text = HYPHEN_BREAK.matcher(text).replaceAll("$1$2");
        text = BULLETS.matcher(text).replaceAll(" ");
        text = WHITESPACE.matcher(text).replaceAll(" ");
        return text.strip();
    }
}
