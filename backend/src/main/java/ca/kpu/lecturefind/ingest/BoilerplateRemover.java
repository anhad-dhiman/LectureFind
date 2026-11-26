package ca.kpu.lecturefind.ingest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Removes boilerplate lines (slide footers, running headers, page numbers) from
 * the pages of ONE lecture before indexing.
 *
 * Idea: a line that appears on a large share of a lecture's pages, such as
 * "Slides modified from IR slides by Chris Manning and Pandu Nayak", is a
 * template line rather than content. Left in, it adds the same words to almost
 * every page, which dilutes term statistics and fills snippets with noise.
 *
 * A line is removed when it appears on at least {@code minFraction} of the
 * lecture's pages AND on at least {@code minPages} pages. Trailing page numbers
 * are ignored when comparing lines ("... Nayak 41" matches "... Nayak 42").
 * Lines that are only a short number (slide numbers) are always removed.
 */
public final class BoilerplateRemover {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern TRAILING_NUMBER = Pattern.compile("\\s*\\d{1,3}$");
    private static final Pattern PAGE_NUMBER_ONLY = Pattern.compile("\\d{1,3}");

    private final double minFraction;
    private final int minPages;

    public BoilerplateRemover(double minFraction, int minPages) {
        this.minFraction = minFraction;
        this.minPages = minPages;
    }

    public static BoilerplateRemover defaults() {
        return new BoilerplateRemover(0.35, 5);
    }

    /**
     * @param rawPages the raw text of each page of one lecture, with line breaks
     * @return the same pages with boilerplate lines removed (line breaks kept)
     */
    public List<String> clean(List<String> rawPages) {
        Set<String> boilerplate = findBoilerplate(rawPages);
        List<String> result = new ArrayList<>(rawPages.size());
        for (String page : rawPages) {
            StringBuilder kept = new StringBuilder();
            for (String line : page.split("\\R")) {
                String trimmed = normalize(line);
                if (trimmed.isEmpty() || PAGE_NUMBER_ONLY.matcher(trimmed).matches()) {
                    continue;
                }
                if (boilerplate.contains(key(trimmed))) {
                    continue;
                }
                kept.append(line).append('\n');
            }
            result.add(kept.toString());
        }
        return result;
    }

    /** The comparison keys of lines repeated on too many pages. */
    public Set<String> findBoilerplate(List<String> rawPages) {
        Map<String, Integer> pagesContaining = new HashMap<>();
        for (String page : rawPages) {
            Set<String> keysOnPage = new HashSet<>();
            for (String line : page.split("\\R")) {
                String k = key(normalize(line));
                if (!k.isEmpty()) {
                    keysOnPage.add(k);
                }
            }
            keysOnPage.forEach(k -> pagesContaining.merge(k, 1, Integer::sum));
        }
        int threshold = Math.max(minPages, (int) Math.ceil(minFraction * rawPages.size()));
        Set<String> result = new HashSet<>();
        pagesContaining.forEach((k, count) -> {
            if (count >= threshold) {
                result.add(k);
            }
        });
        return result;
    }

    private static String normalize(String line) {
        return WHITESPACE.matcher(line).replaceAll(" ").strip();
    }

    private static String key(String normalizedLine) {
        return TRAILING_NUMBER.matcher(normalizedLine).replaceAll("");
    }
}
