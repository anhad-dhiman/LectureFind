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
 */
@Service
public class SearchService {

    public static final int MAX_RESULTS = 100;
    private static final List<String> SOURCE_FIELDS =
            List.of("pageId", "lectureId", "lectureTitle", "fileName", "week", "pageNumber", "text");

    private final ElasticClient elastic;

    public SearchService(ElasticClient elastic) {
        this.elastic = elastic;
    }

    public SearchResponse search(String query, int k, Long lectureId) {
        String q = query == null ? "" : query.strip();
        if (q.isEmpty()) {
            return new SearchResponse(q, List.of(), Map.of(), 0, 0, List.of());
        }
        int size = Math.max(1, Math.min(k, MAX_RESULTS));

        JsonNode response = elastic.search(buildRequest(q, size, lectureId));
        List<String> terms = elastic.analyze(q); // what the analyzer turned the query into, for display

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
                    snippet));
        }
        int total = response.path("hits").path("total").path("value").asInt();
        double tookMs = response.path("took").asDouble();
        return new SearchResponse(q, terms, idf, total, tookMs, hits);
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
}
