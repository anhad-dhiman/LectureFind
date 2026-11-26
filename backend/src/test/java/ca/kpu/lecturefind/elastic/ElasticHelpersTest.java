package ca.kpu.lecturefind.elastic;

import ca.kpu.lecturefind.web.ApiDtos.SegmentDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests for the parts that read Elasticsearch responses; no Elasticsearch needed. */
class ElasticHelpersTest {

    private JsonNode loadExplanation() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/explain-sample.json")) {
            return new ObjectMapper().readTree(in);
        }
    }

    @Test
    void explainParserFindsEachTermsContribution() throws Exception {
        Map<String, Double> scores = ExplainParser.termScores(loadExplanation());
        assertEquals(Map.of("robot", 6.86, "txt", 7.85), scores);
    }

    @Test
    void explainParserFindsIdf() throws Exception {
        Map<String, Double> idf = ExplainParser.idf(loadExplanation());
        assertEquals(Map.of("robot", 4.26, "txt", 4.88), idf);
    }

    @Test
    void explainParserReadsTermNames() {
        assertEquals("robot", ExplainParser.termOf("weight(text:robot in 23) [PerFieldSimilarity], result of:"));
        assertEquals("Synonym(text:ir text:inform)", ExplainParser.termOf("weight(Synonym(text:ir text:inform) in 3) [PerFieldSimilarity]"));
    }

    @Test
    void highlightsBecomeSegments() {
        String text = "Content Delivery Leveraging the robots.txt file Figure";
        List<SegmentDto> segments = Highlights.toSegments("Leveraging the ⟦robots⟧.⟦txt⟧ file", text);
        assertEquals(List.of(
                new SegmentDto("… Leveraging the ", false),
                new SegmentDto("robots", true),
                new SegmentDto(".", false),
                new SegmentDto("txt", true),
                new SegmentDto(" file …", false)), segments);
    }

    @Test
    void noEllipsisWhenFragmentIsTheWholePage() {
        List<SegmentDto> segments = Highlights.toSegments("⟦BM25⟧ ranking", "BM25 ranking");
        assertEquals(List.of(new SegmentDto("BM25", true), new SegmentDto(" ranking", false)), segments);
    }

    @Test
    void searchRequestHasQueryHighlightAndOptionalFilter() {
        SearchService service = new SearchService(null);
        Map<String, Object> withoutFilter = service.buildRequest("robots.txt", 10, null);
        assertEquals(10, withoutFilter.get("size"));
        assertEquals(true, withoutFilter.get("explain"));
        assertTrue(withoutFilter.toString().contains("match={text={query=robots.txt}}"));
        assertTrue(!withoutFilter.toString().contains("filter"));

        Map<String, Object> withFilter = service.buildRequest("robots.txt", 10, 9L);
        assertTrue(withFilter.toString().contains("filter=[{term={lectureId=9}}]"));
    }
}
