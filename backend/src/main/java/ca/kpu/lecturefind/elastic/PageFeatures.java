package ca.kpu.lecturefind.elastic;

import ca.kpu.lecturefind.store.PageRow;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Index-time features of a page, used only by the improved search mode.
 *
 * <ul>
 *   <li><b>kind</b>: "cover" for a lecture's title slide (page 1), "outline" for agenda, recap and
 *       reference slides, "content" for everything else. Cover and outline slides list many topics
 *       without explaining any of them, so the improved query multiplies their score by 0.5.</li>
 *   <li><b>dupGroup</b>: pages with the same group are near-duplicates (the same slide repeated, or an
 *       animation build where each page adds a line). The improved query collapses each group to its
 *       best-scoring page, so one slide does not fill several result positions.</li>
 * </ul>
 */
public final class PageFeatures {

    public static final String COVER = "cover";
    public static final String OUTLINE = "outline";
    public static final String CONTENT = "content";

    /** Slide headings that mark an agenda, recap or reference slide. */
    private static final Pattern OUTLINE_TITLE = Pattern.compile(
            "^(outline|agenda|plan|recap|this (class|chapter|lecture)|today'?s (class|lecture)|references?|contents"
                    + "|in this course|tentative covered topics|course objectives)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Consecutive pages whose word sets overlap at least this much (Jaccard) are near-duplicates. */
    static final double DUPLICATE_SIMILARITY = 0.8;

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");

    private PageFeatures() {
    }

    public static String kind(int pageNumber, String slideTitle) {
        if (pageNumber == 1) {
            return COVER;
        }
        if (slideTitle != null && OUTLINE_TITLE.matcher(slideTitle.strip()).find()) {
            return OUTLINE;
        }
        return CONTENT;
    }

    /**
     * Duplicate group of every page, keyed by page id. The group is the id of the first page in the group.
     * A page joins the previous page's group when both are in the same lecture and their word sets have
     * Jaccard similarity of at least 0.8; a page with exactly the same words as an earlier page of the same
     * lecture joins that page's group even when they are not next to each other.
     *
     * @param pages pages ordered by lecture and page number, as {@code LectureRepository.findAllPages()} returns them
     */
    public static Map<Long, String> dupGroups(List<PageRow> pages) {
        Map<Long, String> groups = new HashMap<>();
        Map<String, String> firstWithSameWords = new HashMap<>();
        PageRow previous = null;
        Set<String> previousWords = Set.of();

        for (PageRow page : pages) {
            Set<String> words = words(page.text());
            String group = String.valueOf(page.id());

            if (previous != null && previous.lectureId() == page.lectureId()
                    && jaccard(previousWords, words) >= DUPLICATE_SIMILARITY) {
                group = groups.get(previous.id());
            }
            String sameWordsKey = page.lectureId() + "|" + String.join(" ", new java.util.TreeSet<>(words));
            String earlier = firstWithSameWords.putIfAbsent(sameWordsKey, group);
            if (earlier != null) {
                group = earlier;
            }

            groups.put(page.id(), group);
            previous = page;
            previousWords = words;
        }
        return groups;
    }

    static Set<String> words(String text) {
        Set<String> words = new HashSet<>();
        if (text == null) {
            return words;
        }
        Matcher m = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            words.add(m.group());
        }
        return words;
    }

    static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 1.0;
        }
        int intersection = 0;
        for (String w : a) {
            if (b.contains(w)) {
                intersection++;
            }
        }
        int union = a.size() + b.size() - intersection;
        return (double) intersection / union;
    }
}
