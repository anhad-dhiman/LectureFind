package ca.kpu.lecturefind.ingest;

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

    private static String shorten(String title) {
        return title.length() <= MAX_LENGTH ? title : title.substring(0, MAX_LENGTH - 1).strip() + "…";
    }
}
