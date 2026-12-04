package ca.kpu.lecturefind.eval;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Retrieval metrics as pure functions: a ranked list in, a number out.
 * No Spring and no Elasticsearch here, so every formula can be unit-tested by hand.
 *
 * Inputs used by every method:
 *   ranked  page keys in the order the engine returned them, e.g. ["3.pdf#12", "5.pdf#4"]
 *   grades  page key to grade (1 or 2); pages missing from the map count as 0
 *
 * For P@k, R@k and reciprocal rank a page is "relevant" when its grade is 1 or more.
 * nDCG uses the grades themselves, so a grade-2 page is worth more than a grade-1 page.
 */
public final class Metrics {

    private Metrics() {
    }

    /** P@k = relevant pages in the top k / k. Always divides by k, even if fewer results came back. */
    public static double precisionAt(List<String> ranked, Map<String, Integer> grades, int k) {
        if (k <= 0) {
            return 0;
        }
        return (double) relevantInTop(ranked, grades, k) / k;
    }

    /** R@k = relevant pages in the top k / all judged relevant pages. */
    public static double recallAt(List<String> ranked, Map<String, Integer> grades, int k) {
        long totalRelevant = grades.values().stream().filter(g -> g > 0).count();
        if (totalRelevant == 0) {
            return 0;
        }
        return (double) relevantInTop(ranked, grades, k) / totalRelevant;
    }

    /** RR = 1 / rank of the first relevant page, or 0 if none was returned. MRR is the mean over queries. */
    public static double reciprocalRank(List<String> ranked, Map<String, Integer> grades) {
        for (int i = 0; i < ranked.size(); i++) {
            if (grade(grades, ranked.get(i)) > 0) {
                return 1.0 / (i + 1);
            }
        }
        return 0;
    }

    /**
     * AP@k (average precision): the mean of P@i taken at every rank i (up to k) that holds a
     * relevant page, divided by ALL judged relevant pages, so relevant pages never returned count as 0.
     * MAP is the mean of AP over queries (lecture 5, slides 31-33).
     */
    public static double averagePrecisionAt(List<String> ranked, Map<String, Integer> grades, int k) {
        long totalRelevant = grades.values().stream().filter(g -> g > 0).count();
        if (totalRelevant == 0) {
            return 0;
        }
        double sum = 0;
        int found = 0;
        int n = Math.min(k, ranked.size());
        for (int i = 0; i < n; i++) {
            if (grade(grades, ranked.get(i)) > 0) {
                found++;
                sum += (double) found / (i + 1);
            }
        }
        return sum / totalRelevant;
    }

    /**
     * nDCG@k = DCG@k / IDCG@k with DCG = sum over ranks i of grade_i / log2(i + 1).
     * IDCG is the DCG of the perfect ranking of ALL judged pages, including pages the
     * engine never returned, so missing a relevant page lowers the score.
     */
    public static double ndcgAt(List<String> ranked, Map<String, Integer> grades, int k) {
        List<Integer> ideal = new ArrayList<>(grades.values());
        ideal.sort(Comparator.reverseOrder());
        double idcg = dcg(ideal, k);
        if (idcg == 0) {
            return 0;
        }
        List<Integer> actual = new ArrayList<>();
        for (String key : ranked) {
            actual.add(grade(grades, key));
        }
        return dcg(actual, k) / idcg;
    }

    /** DCG of a list of grades in rank order, cut at k. */
    static double dcg(List<Integer> gradesInRankOrder, int k) {
        double sum = 0;
        int n = Math.min(k, gradesInRankOrder.size());
        for (int i = 0; i < n; i++) {
            int rank = i + 1;
            sum += gradesInRankOrder.get(i) / log2(rank + 1);
        }
        return sum;
    }

    private static int relevantInTop(List<String> ranked, Map<String, Integer> grades, int k) {
        int count = 0;
        int n = Math.min(k, ranked.size());
        for (int i = 0; i < n; i++) {
            if (grade(grades, ranked.get(i)) > 0) {
                count++;
            }
        }
        return count;
    }

    private static int grade(Map<String, Integer> grades, String key) {
        return grades.getOrDefault(key, 0);
    }

    private static double log2(double x) {
        return Math.log(x) / Math.log(2);
    }
}
