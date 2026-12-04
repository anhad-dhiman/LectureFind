package ca.kpu.lecturefind.eval;

import ca.kpu.lecturefind.elastic.SearchMode;
import ca.kpu.lecturefind.elastic.SearchService;
import ca.kpu.lecturefind.eval.EvalReport.Averages;
import ca.kpu.lecturefind.eval.EvalReport.Pool;
import ca.kpu.lecturefind.eval.EvalReport.PoolHit;
import ca.kpu.lecturefind.eval.EvalReport.PoolQuery;
import ca.kpu.lecturefind.eval.EvalReport.QueryResult;
import ca.kpu.lecturefind.web.ApiDtos.HitDto;
import ca.kpu.lecturefind.web.ApiDtos.SegmentDto;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Evaluation harness: runs every query in qrels.json through the real search
 * (the same SearchService the UI uses) and scores the results against the judgments.
 *
 * The qrels are read on every call, so you can edit them and re-run without restarting,
 * as long as they are read from a file (set lecturefind.eval.qrels-file, see EVAL.md).
 * Otherwise the copy packaged at resources/eval/qrels.json is used.
 *
 * Two query sets: "dev" (qrels.json), which may be looked at while tuning, and "holdout"
 * (qrels-holdout.json, or lecturefind.eval.holdout-file), which is only run at the end to check
 * that the improvements also help queries nobody tuned for.
 */
@Service
public class EvalService {

    static final int K_PRECISION = 5;
    static final int K_DEPTH = 10;
    private static final String CLASSPATH_QRELS = "eval/qrels.json";
    private static final String CLASSPATH_HOLDOUT = "eval/qrels-holdout.json";

    /** Which judgments to evaluate against. */
    public enum QuerySet {
        DEV, HOLDOUT;

        public static QuerySet parse(String value) {
            return value != null && value.strip().equalsIgnoreCase("holdout") ? HOLDOUT : DEV;
        }

        public String label() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final SearchService searchService;
    private final ObjectMapper json;
    private final String qrelsFile;
    private final String holdoutFile;

    public EvalService(SearchService searchService, ObjectMapper json,
                       @Value("${lecturefind.eval.qrels-file:}") String qrelsFile,
                       @Value("${lecturefind.eval.holdout-file:}") String holdoutFile) {
        this.searchService = searchService;
        this.json = json;
        this.qrelsFile = qrelsFile;
        this.holdoutFile = holdoutFile;
    }

    /** Baseline mode on the dev set. */
    public EvalReport run(String label) {
        return run(label, SearchMode.BASELINE, QuerySet.DEV);
    }

    /** Runs all judged queries in one mode and returns per-query metrics plus averages. */
    public EvalReport run(String label, SearchMode mode, QuerySet set) {
        List<EvalQuery> queries = loadQueries(set);
        List<QueryResult> results = new ArrayList<>();
        List<String> unjudged = new ArrayList<>();

        for (EvalQuery q : queries) {
            if (!q.isJudged()) {
                unjudged.add(q.id());
                continue;
            }
            Map<String, Integer> grades = q.grades();
            List<String> ranked = rankedKeys(q.query(), K_DEPTH, mode);

            List<String> top10 = ranked.stream()
                    .map(key -> key + " [" + grades.getOrDefault(key, 0) + "]")
                    .toList();
            List<String> missed = grades.entrySet().stream()
                    .filter(e -> e.getValue() >= 2 && !ranked.contains(e.getKey()))
                    .map(Map.Entry::getKey)
                    .toList();

            results.add(new QueryResult(
                    q.id(), q.type(), q.query(),
                    round(Metrics.precisionAt(ranked, grades, K_PRECISION)),
                    round(Metrics.recallAt(ranked, grades, K_DEPTH)),
                    round(Metrics.averagePrecisionAt(ranked, grades, K_DEPTH)),
                    round(Metrics.reciprocalRank(ranked, grades)),
                    round(Metrics.ndcgAt(ranked, grades, K_DEPTH)),
                    top10, missed));
        }

        Map<String, Averages> byType = new LinkedHashMap<>();
        results.stream()
                .collect(Collectors.groupingBy(QueryResult::type, LinkedHashMap::new, Collectors.toList()))
                .forEach((type, group) -> byType.put(type, average(group)));

        return new EvalReport(label, mode.label(), set.label(), average(results), byType, unjudged, results);
    }

    /**
     * Candidate pages for grading: the top {@code depth} results for every query,
     * with the grade already in qrels.json. Grade these, and also browse the lecture
     * that teaches the topic for relevant pages the search missed.
     */
    public Pool pool(int depth, SearchMode mode, QuerySet set) {
        List<PoolQuery> out = new ArrayList<>();
        for (EvalQuery q : loadQueries(set)) {
            Map<String, Integer> grades = q.grades();
            List<PoolHit> candidates = new ArrayList<>();
            int rank = 1;
            for (HitDto hit : searchService.search(q.query(), depth, null, mode).hits()) {
                String key = EvalQuery.key(hit.fileName(), hit.pageNumber());
                String snippet = hit.snippet().stream().map(SegmentDto::text).collect(Collectors.joining());
                candidates.add(new PoolHit(rank++, key, hit.fileName(), hit.pageNumber(), hit.lectureTitle(),
                        round(hit.score()), grades.getOrDefault(key, 0), snippet));
            }
            out.add(new PoolQuery(q.id(), q.type(), q.query(), candidates));
        }
        return new Pool("Grade 2 = answers the query, 1 = related. Also add relevant pages the search missed.",
                mode.label(), set.label(), out);
    }

    /** Page keys of the top k results, in rank order. */
    private List<String> rankedKeys(String query, int k, SearchMode mode) {
        return searchService.search(query, k, null, mode).hits().stream()
                .map(hit -> EvalQuery.key(hit.fileName(), hit.pageNumber()))
                .toList();
    }

    private static Averages average(List<QueryResult> group) {
        if (group.isEmpty()) {
            return new Averages(0, 0, 0, 0, 0, 0);
        }
        return new Averages(
                group.size(),
                round(group.stream().mapToDouble(QueryResult::p5).average().orElse(0)),
                round(group.stream().mapToDouble(QueryResult::r10).average().orElse(0)),
                round(group.stream().mapToDouble(QueryResult::ap10).average().orElse(0)),
                round(group.stream().mapToDouble(QueryResult::rr).average().orElse(0)),
                round(group.stream().mapToDouble(QueryResult::ndcg10).average().orElse(0)));
    }

    private List<EvalQuery> loadQueries(QuerySet set) {
        TypeReference<List<EvalQuery>> type = new TypeReference<>() {
        };
        String file = set == QuerySet.HOLDOUT ? holdoutFile : qrelsFile;
        String classpath = set == QuerySet.HOLDOUT ? CLASSPATH_HOLDOUT : CLASSPATH_QRELS;
        try {
            if (file != null && !file.isBlank()) {
                try (InputStream in = Files.newInputStream(Path.of(file))) {
                    return json.readValue(in, type);
                }
            }
            ClassPathResource resource = new ClassPathResource(classpath);
            if (!resource.exists()) {
                throw new IllegalStateException("No " + set.label() + " judgments: add src/main/resources/" + classpath
                        + " (and rebuild) or set " + (set == QuerySet.HOLDOUT ? "QRELS_HOLDOUT_FILE" : "QRELS_FILE"));
            }
            try (InputStream in = resource.getInputStream()) {
                return json.readValue(in, type);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + set.label() + " qrels: " + e.getMessage(), e);
        }
    }

    private static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }
}
