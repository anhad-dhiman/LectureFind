package ca.kpu.lecturefind.elastic;

import java.util.Locale;

/**
 * Which ranking to use.
 *
 * <ul>
 *   <li>BASELINE: plain BM25 match on the page text, index lecture-pages (the original engine).</li>
 *   <li>IMPROVED: index lecture-pages-v2 with synonyms, question-word stopwords, b = 0.35, a small
 *       slide-title boost, a boost for pages matching most of the query, half score for cover and
 *       outline slides, and near-duplicate pages collapsed.</li>
 * </ul>
 * The API default is BASELINE, so existing calls keep their meaning.
 */
public enum SearchMode {
    BASELINE, IMPROVED;

    /** "improved" (any case) gives IMPROVED; anything else, including null, gives BASELINE. */
    public static SearchMode parse(String value) {
        return value != null && value.strip().toLowerCase(Locale.ROOT).equals("improved") ? IMPROVED : BASELINE;
    }

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
