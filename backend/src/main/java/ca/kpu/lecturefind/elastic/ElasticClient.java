package ca.kpu.lecturefind.elastic;

import ca.kpu.lecturefind.config.LectureFindProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Thin wrapper around the Elasticsearch REST API.
 *
 * Every method sends the same JSON request you could type in Kibana Dev Tools,
 * so each call here can be tried by hand. For example, {@link #search} is:
 * <pre>
 *   POST /lecture-pages/_search
 *   { "query": { ... }, "highlight": { ... } }
 * </pre>
 */
@Component
public class ElasticClient {

    /** Name of the analyzer defined in resources/elastic/lecture-pages.json. */
    public static final String ANALYZER = "lecture_english";

    private static final MediaType NDJSON = MediaType.parseMediaType("application/x-ndjson");

    private final RestClient http;
    private final ObjectMapper json;
    private final String index;

    public ElasticClient(RestClient elasticRestClient, ObjectMapper json, LectureFindProperties props) {
        this.http = elasticRestClient;
        this.json = json;
        this.index = props.elastic().index();
    }

    public String index() {
        return index;
    }

    /** GET / : cluster name and version. */
    public JsonNode info() {
        return http.get().uri("/").retrieve().body(JsonNode.class);
    }

    /** DELETE /{index} (if it exists), then PUT /{index} with the given settings and mappings. */
    public void recreateIndex(String settingsAndMappingsJson) {
        http.delete().uri("/{index}", index)
                .exchange((request, response) -> response.getStatusCode().value()); // 404 = did not exist, fine
        http.put().uri("/{index}", index)
                .contentType(MediaType.APPLICATION_JSON)
                .body(settingsAndMappingsJson)
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * POST /_bulk : indexes many documents in one request.
     * Each document takes two lines: an action line, then the document itself.
     *
     * @param docs map of document id to document
     * @return list of error messages (empty when everything was indexed)
     */
    public List<String> bulkIndex(Map<String, Map<String, Object>> docs) {
        StringBuilder ndjson = new StringBuilder();
        for (Map.Entry<String, Map<String, Object>> doc : docs.entrySet()) {
            ndjson.append(toJson(Map.of("index", Map.of("_index", index, "_id", doc.getKey())))).append('\n');
            ndjson.append(toJson(doc.getValue())).append('\n');
        }
        JsonNode response = http.post().uri("/_bulk?refresh=true")
                .contentType(NDJSON)
                .body(ndjson.toString())
                .retrieve()
                .body(JsonNode.class);

        List<String> errors = new ArrayList<>();
        if (response != null && response.path("errors").asBoolean()) {
            for (JsonNode item : response.path("items")) {
                JsonNode error = item.path("index").path("error");
                if (!error.isMissingNode()) {
                    errors.add(item.path("index").path("_id").asText() + ": " + error.path("reason").asText());
                }
            }
        }
        return errors;
    }

    /** POST /{index}/_search with the given request body. */
    public JsonNode search(Map<String, Object> body) {
        return http.post().uri("/{index}/_search", index)
                .contentType(MediaType.APPLICATION_JSON)
                .body(toJson(body))
                .retrieve()
                .body(JsonNode.class);
    }

    /** POST /{index}/_analyze : shows which terms the analyzer makes from some text. */
    public List<String> analyze(String text) {
        JsonNode response = http.post().uri("/{index}/_analyze", index)
                .contentType(MediaType.APPLICATION_JSON)
                .body(toJson(Map.of("analyzer", ANALYZER, "text", text)))
                .retrieve()
                .body(JsonNode.class);
        List<String> terms = new ArrayList<>();
        if (response != null) {
            for (JsonNode token : response.path("tokens")) {
                String term = token.path("token").asText();
                if (!terms.contains(term)) {
                    terms.add(term);
                }
            }
        }
        return terms;
    }

    /** GET /{index}/_stats/docs,store : document count and index size on disk. */
    public JsonNode indexStats() {
        return http.get().uri("/{index}/_stats/docs,store", index).retrieve().body(JsonNode.class);
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize request", e);
        }
    }
}
