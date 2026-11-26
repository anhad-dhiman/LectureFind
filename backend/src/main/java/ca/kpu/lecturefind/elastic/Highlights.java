package ca.kpu.lecturefind.elastic;

import ca.kpu.lecturefind.web.ApiDtos.SegmentDto;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns an Elasticsearch highlight fragment into plain and highlighted segments.
 *
 * We ask Elasticsearch to wrap matches in the markers below instead of HTML
 * tags like &lt;em&gt;, then split on them here. The frontend renders segments
 * as text, so slide content can never be injected into the page as HTML.
 */
public final class Highlights {

    public static final String PRE = "⟦";   // ⟦
    public static final String POST = "⟧";  // ⟧

    private Highlights() {
    }

    /**
     * @param fragment the highlighted fragment from Elasticsearch, e.g. "the ⟦robots⟧.⟦txt⟧ file"
     * @param fullText the whole page text, used to decide whether to add "…" at either end
     */
    public static List<SegmentDto> toSegments(String fragment, String fullText) {
        List<SegmentDto> segments = new ArrayList<>();
        if (fragment == null || fragment.isEmpty()) {
            return segments;
        }
        String plain = fragment.replace(PRE, "").replace(POST, "").strip();
        String text = fullText == null ? "" : fullText.strip();
        boolean cutStart = !text.startsWith(plain);
        boolean cutEnd = !text.endsWith(plain);

        StringBuilder pending = new StringBuilder(cutStart ? "… " : "");
        int i = 0;
        while (i < fragment.length()) {
            int open = fragment.indexOf(PRE, i);
            if (open < 0) {
                pending.append(fragment, i, fragment.length());
                break;
            }
            int close = fragment.indexOf(POST, open);
            if (close < 0) {
                pending.append(fragment, i, fragment.length());
                break;
            }
            pending.append(fragment, i, open);
            if (!pending.isEmpty()) {
                segments.add(new SegmentDto(pending.toString(), false));
                pending.setLength(0);
            }
            segments.add(new SegmentDto(fragment.substring(open + PRE.length(), close), true));
            i = close + POST.length();
        }
        if (cutEnd) {
            pending.append(" …");
        }
        if (!pending.isEmpty()) {
            segments.add(new SegmentDto(pending.toString(), false));
        }
        return segments;
    }
}
