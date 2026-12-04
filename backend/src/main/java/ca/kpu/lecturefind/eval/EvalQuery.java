package ca.kpu.lecturefind.eval;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One test query from resources/eval/qrels.json with its relevance judgments.
 *
 * @param id        short id, e.g. "q01"
 * @param type      query category (exact, paraphrase, question, short, multi), used to average per type
 * @param query     the text a student would type
 * @param judgments relevant pages; every page not listed counts as grade 0
 */
public record EvalQuery(String id, String type, String query, List<Judgment> judgments) {

    public EvalQuery {
        if (judgments == null) judgments = List.of();
        if (type == null || type.isBlank()) type = "untyped";
    }

    /** Stable page key used everywhere in the evaluation, e.g. "3.pdf#12". */
    public static String key(String fileName, int page) {
        return fileName + "#" + page;
    }

    /** Page key to grade, for the metric functions. */
    public Map<String, Integer> grades() {
        Map<String, Integer> grades = new LinkedHashMap<>();
        for (Judgment j : judgments) {
            if (j.grade() > 0) {
                grades.merge(j.key(), j.grade(), Math::max);
            }
        }
        return grades;
    }

    public boolean isJudged() {
        return !grades().isEmpty();
    }
}
