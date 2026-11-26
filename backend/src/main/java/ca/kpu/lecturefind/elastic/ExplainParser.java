package ca.kpu.lecturefind.elastic;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Elasticsearch's {@code _explanation} tree (returned when a search has
 * {@code "explain": true}) and pulls out, for each query term, its BM25
 * contribution to the score and its idf.
 *
 * The tree looks like this for the query "robots.txt":
 * <pre>
 * 14.71 "sum of:"
 *   6.86 "weight(text:robot in 23) [PerFieldSimilarity], result of:"
 *     6.86 "score(freq=2.0), computed as boost * idf * tf from:"
 *       2.2  "boost"
 *       4.26 "idf, computed as log(1 + (N - n + 0.5) / (n + 0.5)) from:"
 *       0.73 "tf, computed as freq / (freq + k1 * (1 - b + b * dl / avgdl)) from:"
 *   7.85 "weight(text:txt in 23) [PerFieldSimilarity], result of:"
 *     ...
 * </pre>
 * Every "weight(field:term in doc)" node is one term's contribution.
 */
public final class ExplainParser {

    private static final Pattern FIELD_TERM = Pattern.compile("^\\w+:(\\S+)$");

    private ExplainParser() {
    }

    /** Term to its share of the score, e.g. {robot=6.86, txt=7.85}. */
    public static Map<String, Double> termScores(JsonNode explanation) {
        Map<String, Double> scores = new LinkedHashMap<>();
        collect(explanation, scores, false);
        return scores;
    }

    /** Term to its idf, e.g. {robot=4.26, txt=4.88}. */
    public static Map<String, Double> idf(JsonNode explanation) {
        Map<String, Double> idf = new LinkedHashMap<>();
        collect(explanation, idf, true);
        return idf;
    }

    private static void collect(JsonNode node, Map<String, Double> out, boolean wantIdf) {
        if (node == null || node.isMissingNode()) {
            return;
        }
        String description = node.path("description").asText("");
        if (description.startsWith("weight(")) {
            String term = termOf(description);
            if (term != null) {
                double value = wantIdf ? findIdf(node) : node.path("value").asDouble();
                out.merge(term, value, wantIdf ? Math::max : Double::sum);
            }
            return; // a term's sub-tree holds no other terms
        }
        for (JsonNode child : node.path("details")) {
            collect(child, out, wantIdf);
        }
    }

    /** "weight(text:robot in 23) [...]" gives "robot"; "weight(Synonym(text:ir text:inform) in 3)" gives "Synonym(...)". */
    static String termOf(String description) {
        int end = description.lastIndexOf(" in ");
        if (end <= 7) {
            return null;
        }
        String inner = description.substring(7, end);
        Matcher m = FIELD_TERM.matcher(inner);
        return m.matches() ? m.group(1) : inner;
    }

    private static double findIdf(JsonNode node) {
        if (node.path("description").asText("").startsWith("idf")) {
            return node.path("value").asDouble();
        }
        for (JsonNode child : node.path("details")) {
            double idf = findIdf(child);
            if (idf > 0) {
                return idf;
            }
        }
        return 0;
    }
}
