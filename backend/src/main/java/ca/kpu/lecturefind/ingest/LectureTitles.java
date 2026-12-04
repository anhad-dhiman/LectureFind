package ca.kpu.lecturefind.ingest;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out a human-readable lecture title from the first page of the PDF.
 *
 * The INFO 4105 title slides read "&lt;Title&gt; INFO 4105 ...", e.g.
 * "Index Construction and Compression INFO 4105", so we take the text before
 * the course code. Otherwise we fall back to the first line, then the file name.
 */
public final class LectureTitles {

    private static final Pattern BEFORE_COURSE_CODE = Pattern.compile("^(.{3,120}?)\\s+INFO\\s*4105\\b", Pattern.DOTALL);
    private static final int MAX_LENGTH = 90;

    private LectureTitles() {
    }

    public static String fromFirstPage(String firstPageText, String fileName) {
        String text = firstPageText == null ? "" : firstPageText.replaceAll("\\s+", " ").strip();
        Matcher m = BEFORE_COURSE_CODE.matcher(text);
        if (m.find()) {
            return shorten(m.group(1).strip());
        }
        if (firstPageText != null) {
            for (String line : firstPageText.split("\\R")) {
                String trimmed = line.strip();
                if (trimmed.length() >= 3) {
                    return shorten(trimmed);
                }
            }
        }
        return fileName.replaceFirst("(?i)\\.pdf$", "").replace('_', ' ');
    }

    private static final Pattern NUMBERED_FILE = Pattern.compile("^(\\d{1,2})\\.pdf$", Pattern.CASE_INSENSITIVE);
    private static final Pattern WEEK_IN_NAME = Pattern.compile("week[ _-]?(\\d{1,2})", Pattern.CASE_INSENSITIVE);

    /**
     * Course week of a lecture file, from names like "3.pdf" or "4105_week10.pdf".
     * Returns null when the name carries no week number.
     */
    public static Integer weekNumber(String fileName) {
        Matcher numbered = NUMBERED_FILE.matcher(fileName);
        if (numbered.matches()) {
            return Integer.parseInt(numbered.group(1));
        }
        Matcher week = WEEK_IN_NAME.matcher(fileName);
        return week.find() ? Integer.parseInt(week.group(1)) : null;
    }

    // Slide headings come before the first bullet. These are the bullet glyphs seen in the course PDFs.
    private static final Pattern SLIDE_BULLET = Pattern.compile(
            "[\\u2022\\u25CF\\u25AA\\u25A0\\u25E6\\u25CB\\u2023\\u2043\\u27A2\\u2756\\u3009\\uF0B7\\uF0A7\\uF0D8]");
    // Manning-style section markers ("Sec. 6.2.1", "Ch. 5") sit in a slide corner and are not part of the heading.
    private static final Pattern SECTION_MARK = Pattern.compile("(?i)\\b(Sec|Ch)\\.\\s*[\\d.]+");
    // Attribution lines that survive boilerplate removal when PDFBox splits them differently on some pages.
    private static final Pattern CREDIT = Pattern.compile(
            "(?i)(Slides?\\s+(made\\s+and\\s+)?modified\\s+from|,?\\s*and\\s+slides\\s+from\\s+W\\.?\\s*Bruce\\s+Croft).*");
    private static final Pattern NUMBER_ONLY = Pattern.compile("^\\d{1,3}$");
    private static final int SLIDE_TITLE_WORDS = 12;

    /**
     * Heading of one slide: the text before the first bullet, without section markers,
     * attribution text or slide numbers, cut to 12 words and 90 characters.
     * Expects the page after boilerplate removal and before TextCleaner, so bullets and
     * line breaks are still there. Returns "" when nothing usable is found.
     */
    public static String slideTitle(String page) {
        if (page == null || page.isBlank()) {
            return "";
        }
        StringBuilder kept = new StringBuilder();
        for (String line : page.split("\\R")) {
            String trimmed = line.strip();
            if (trimmed.isEmpty() || NUMBER_ONLY.matcher(trimmed).matches()) {
                continue;
            }
            kept.append(trimmed).append(' ');
        }
        String text = SECTION_MARK.matcher(kept).replaceAll(" ");
        text = CREDIT.matcher(text).replaceFirst(" ");
        String beforeBullet = SLIDE_BULLET.split(text, 2)[0];
        String[] words = beforeBullet.strip().split("\\s+");
        String title = String.join(" ", Arrays.copyOf(words, Math.min(words.length, SLIDE_TITLE_WORDS)));
        return title.length() <= MAX_LENGTH ? title : title.substring(0, MAX_LENGTH).strip();
    }

    private static String shorten(String title) {
        return title.length() <= MAX_LENGTH ? title : title.substring(0, MAX_LENGTH - 1).strip() + "…";
    }
}
