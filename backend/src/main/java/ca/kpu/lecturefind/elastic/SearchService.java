package ca.kpu.lecturefind.elastic;

import ca.kpu.lecturefind.web.ApiDtos.HitDto;
import ca.kpu.lecturefind.web.ApiDtos.SearchResponse;
import ca.kpu.lecturefind.web.ApiDtos.SegmentDto;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs a search against Elasticsearch and turns the response into our API shape.
 *
 * The request it sends is (with an optional lecture filter):
 * <pre>
 * POST /lecture-pages/_search
 * {
 *   "size": 20,
 *   "query": {
 *     "bool": {
 *       "must":   { "match": { "text": "robots.txt" } },          // scored with BM25
 *       "filter": [ { "term": { "lectureId": 9 } } ]               // yes/no, does not change scores
 *     }
 *   },
 *   "highlight": { "fields": { "text": { "fragment_size": 200, "number_of_fragments": 1 } } },
 *   "explain": true                                                 // BM25 breakdown per hit
 * }
 * </pre>
 *
 * With mode=improved it searches lecture-pages-v2 instead, see {@link #buildImprovedRequest}.
 */
@Service
public class SearchService {

    public static final int MAX_RESULTS = 100;
    private static final List<String> SOURCE_FIELDS =
            List.of("pageId", "lectureId", "lectureTitle", "fileName", "week", "pageNumber", "text");
    private static final List<String> IMPROVED_SOURCE_FIELDS =
            List.of("pageId", "lectureId", "lectureTitle", "fileName", "week", "pageNumber", "text", "slideTitle", "pageKind");

    /** Improved mode: weight of a slide-title match relative to a text match. */
    static final double SLIDE_TITLE_BOOST = 0.25;
    /** Improved mode: a page matching at least this share of the query terms gets an extra boost. */
    static final String MOST_TERMS = "75%";
    /** Improved mode: size of that extra boost, relative to the main text match (0.5 = up to 1.5x). */
    static final double MOST_TERMS_BOOST = 0.5;
    /** Improved mode: score multiplier for cover and outline slides. */
    static final double COVER_OUTLINE_PENALTY = 0.5;

    private final ElasticClient elastic;

    public SearchService(ElasticClient elastic) {
        this.elastic = elastic;
    }

    /** Baseline search (the original engine). */
    public SearchResponse search(String query, int k, Long lectureId) {
        return search(query, k, lectureId, SearchMode.BASELINE);
    }

    public SearchResponse search(String query, int k, Long lectureId, SearchMode mode) {
        String q = query == null ? "" : query.strip();
        if (q.isEmpty()) {
            return new SearchResponse(q, List.of(), Map.of(), 0, 0, List.of(), mode.label());
        }
        int size = Math.max(1, Math.min(k, MAX_RESULTS));
        boolean improved = mode == SearchMode.IMPROVED;

        JsonNode response = improved
                ? elastic.search(elastic.improvedIndex(), buildImprovedRequest(q, size, lectureId))
                : elastic.search(buildRequest(q, size, lectureId));
        // what the analyzer turned the query into, for display
        List<String> terms = improved
                ? elastic.analyze(elastic.improvedIndex(), ElasticClient.IMPROVED_SEARCH_ANALYZER, q)
                : elastic.analyze(q);

        Map<String, Double> idf = new LinkedHashMap<>();
        List<HitDto> hits = new ArrayList<>();
        for (JsonNode hit : response.path("hits").path("hits")) {
            JsonNode src = hit.path("_source");
            JsonNode explanation = hit.path("_explanation");
            ExplainParser.idf(explanation).forEach((term, value) -> idf.merge(term, value, Math::max));

            String text = src.path("text").asText("");
            JsonNode fragment = hit.path("highlight").path("text").path(0);
            List<SegmentDto> snippet = fragment.isMissingNode()
                    ? Highlights.toSegments(text.length() > 200 ? text.substring(0, 200) : text, text)
                    : Highlights.toSegments(fragment.asText(), text);

            hits.add(new HitDto(
                    src.path("pageId").asLong(),
                    src.path("lectureId").asLong(),
                    src.path("lectureTitle").asText(),
                    src.path("fileName").asText(),
                    src.path("week").isNumber() ? src.path("week").asInt() : null,
                    src.path("pageNumber").asInt(),
                    hit.path("_score").asDouble(),
                    ExplainParser.termScores(explanation),
                    snippet,
                    improved ? src.path("slideTitle").asText("") : null,
                    improved ? src.path("pageKind").asText(PageFeatures.CONTENT) : null,
                    improved && isCoverOrOutline(src.path("pageKind").asText("")) ? COVER_OUTLINE_PENALTY : 1.0));
        }
        int total = response.path("hits").path("total").path("value").asInt();
        double tookMs = response.path("took").asDouble();
        return new SearchResponse(q, terms, idf, total, tookMs, hits, mode.label());
    }

    private static boolean isCoverOrOutline(String kind) {
        return PageFeatures.COVER.equals(kind) || PageFeatures.OUTLINE.equals(kind);
    }

    /** Builds the search request body; see the class comment for the JSON it produces. */
    Map<String, Object> buildRequest(String q, int size, Long lectureId) {
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("must", Map.of("match", Map.of("text", Map.of("query", q))));
        if (lectureId != null) {
            bool.put("filter", List.of(Map.of("term", Map.of("lectureId", lectureId))));
        }

        Map<String, Object> textHighlight = new LinkedHashMap<>();
        textHighlight.put("fragment_size", 200);
        textHighlight.put("number_of_fragments", 1);
        textHighlight.put("no_match_size", 200);

        Map<String, Object> highlight = new LinkedHashMap<>();
        highlight.put("pre_tags", List.of(Highlights.PRE));
        highlight.put("post_tags", List.of(Highlights.POST));
        highlight.put("fields", Map.of("text", textHighlight));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("size", size);
        body.put("track_total_hits", true);
        body.put("_source", SOURCE_FIELDS);
        body.put("query", Map.of("bool", bool));
        body.put("highlight", highlight);
        body.put("explain", true);
        return body;
    }

    /**
     * The improved request, against lecture-pages-v2:
     * <pre>
     * {
     *   "query": {
     *     "function_score": {
     *       "query": {
     *         "bool": {
     *           "must":   { "multi_match": { "query": q, "fields": ["text", "slideTitle^0.25"], "type": "most_fields" } },
     *           "should": [ { "match": { "text": { "query": q, "minimum_should_match": "75%", "boost": 0.5 } } } ],
     *           "filter": [ { "term": { "lectureId": 9 } } ]
     *         }
     *       },
     *       "functions": [ { "filter": { "terms": { "pageKind": ["cover", "outline"] } }, "weight": 0.5 } ],
     *       "score_mode": "multiply", "boost_mode": "multiply"
     *     }
     *   },
     *   "collapse": { "field": "dupGroup" },
     *   "highlight": { ... }, "explain": true
     * }
     * </pre>
     * The text and slideTitle fields use the lecture_search analyzer at query time (synonyms, question
     * words removed) and BM25 with b = 0.35; both are set in lecture-pages-v2.json, not here.
     */
    Map<String, Object> buildImprovedRequest(String q, int size, Long lectureId) {
        Map<String, Object> multiMatch = new LinkedHashMap<>();
        multiMatch.put("query", q);
        multiMatch.put("fields", List.of("text", "slideTitle^" + SLIDE_TITLE_BOOST));
        multiMatch.put("type", "most_fields");

        Map<String, Object> mostTerms = new LinkedHashMap<>();
        mostTerms.put("query", q);
        mostTerms.put("minimum_should_match", MOST_TERMS);
        mostTerms.put("boost", MOST_TERMS_BOOST);

        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("must", Map.of("multi_match", multiMatch));
        bool.put("should", List.of(Map.of("match", Map.of("text", mostTerms))));
        if (lectureId != null) {
            bool.put("filter", List.of(Map.of("term", Map.of("lectureId", lectureId))));
        }

        Map<String, Object> penalty = new LinkedHashMap<>();
        penalty.put("filter", Map.of("terms", Map.of("pageKind", List.of(PageFeatures.COVER, PageFeatures.OUTLINE))));
        penalty.put("weight", COVER_OUTLINE_PENALTY);

        Map<String, Object> functionScore = new LinkedHashMap<>();
        functionScore.put("query", Map.of("bool", bool));
        functionScore.put("functions", List.of(penalty));
        functionScore.put("score_mode", "multiply");
        functionScore.put("boost_mode", "multiply");

        Map<String, Object> body = buildRequest(q, size, lectureId);
        body.put("_source", IMPROVED_SOURCE_FIELDS);
        body.put("query", Map.of("function_score", functionScore));
        body.put("collapse", Map.of("field", "dupGroup"));
        return body;
    }
}
