package ca.kpu.lecturefind.web;

import java.util.List;
import java.util.Map;

/** JSON shapes returned by the REST API. */
public final class ApiDtos {

    private ApiDtos() {
    }

    /**
     * @param terms     the query after Elasticsearch's analyzer (lowercased, stopwords removed, stemmed)
     * @param idf       idf of each query term, taken from Elasticsearch's explain output
     * @param totalHits number of pages that match at least one term
     * @param tookMs    time Elasticsearch spent on the search
     * @param mode      "baseline" or "improved"
     */
    public record SearchResponse(String query, List<String> terms, Map<String, Double> idf,
                                 int totalHits, double tookMs, List<HitDto> hits, String mode) {
    }

    /**
     * @param slideTitle heading of the slide; only in mode=improved (null in baseline)
     * @param pageKind   "cover", "outline" or "content"; only in mode=improved (null in baseline)
     * @param penalty    score multiplier applied to this page (0.5 for cover and outline slides in mode=improved, else 1)
     */
    public record HitDto(long pageId, long lectureId, String lectureTitle, String fileName, Integer week,
                         int pageNumber, double score, Map<String, Double> termScores, List<SegmentDto> snippet,
                         String slideTitle, String pageKind, double penalty) {
    }

    public record SegmentDto(String text, boolean highlight) {
    }

    public record LectureDto(long id, String title, String fileName, Integer week, int pageCount) {
    }

    public record PageDto(long id, long lectureId, String lectureTitle, int pageNumber, String text) {
    }

    public record StatsDto(int lectures, long pages, long indexSizeKb, long lastIndexMs,
                           String elasticsearchVersion, String index) {
    }

    public record ErrorDto(String error) {
    }
}
