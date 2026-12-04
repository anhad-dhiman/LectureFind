package ca.kpu.lecturefind.eval;

import java.util.List;
import java.util.Map;

/**
 * JSON returned by GET /api/eval.
 *
 * @param label     free text echoed back (e.g. "baseline", "+ slide titles") so saved runs are easy to tell apart
 * @param mode      search mode that was evaluated: "baseline" or "improved"
 * @param set       query set: "dev" (qrels.json, used while tuning) or "holdout" (qrels-holdout.json)
 * @param overall   averages over all judged queries
 * @param byType    averages per query type (exact, paraphrase, ...)
 * @param unjudged  ids of queries with no judgments yet; they are left out of the averages
 * @param queries   per-query results, to see which queries got better or worse
 */
public record EvalReport(String label, String mode, String set, Averages overall, Map<String, Averages> byType,
                         List<String> unjudged, List<QueryResult> queries) {

    /** Mean of each metric over a group of queries. */
    public record Averages(int queries, double p5, double r10, double map10, double mrr, double ndcg10) {
    }

    /**
     * @param top10  page keys the engine returned, in order, each marked with its grade, e.g. "3.pdf#12 [2]"
     * @param missed grade-2 pages that did not make the top 10: the first thing to look at when tuning
     */
    public record QueryResult(String id, String type, String query, double p5, double r10, double ap10,
                              double rr, double ndcg10, List<String> top10, List<String> missed) {
    }

    /** JSON returned by GET /api/eval/pool: candidate pages to grade for each query. */
    public record Pool(String hint, String mode, String set, List<PoolQuery> queries) {
    }

    public record PoolQuery(String id, String type, String query, List<PoolHit> candidates) {
    }

    /**
     * @param key          page key to copy into qrels.json ("fileName#page")
     * @param currentGrade grade already in qrels.json, 0 if not judged yet
     */
    public record PoolHit(int rank, String key, String fileName, int page, String lectureTitle,
                          double score, int currentGrade, String snippet) {
    }
}
