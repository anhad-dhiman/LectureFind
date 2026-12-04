package ca.kpu.lecturefind.eval;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Worked example (the same one used on the slides):
 * judgments A=2, B=2, C=1; the engine returns X, A, Y, C, B.
 *
 *   rank   1  2  3  4  5
 *   page   X  A  Y  C  B
 *   grade  0  2  0  1  2
 *
 *   P@5 = 3/5 = 0.6        R@5 = 3/3 = 1.0        RR = 1/2 = 0.5
 *   AP@5 = (P@2 + P@4 + P@5) / 3 = (1/2 + 2/4 + 3/5) / 3 = 0.533
 *   DCG@5  = 2/log2(3) + 1/log2(5) + 2/log2(6) = 2.467
 *   IDCG@5 = 2/log2(2) + 2/log2(3) + 1/log2(4) = 3.762      nDCG@5 = 0.656
 */
class MetricsTest {

    private static final Map<String, Integer> GRADES = Map.of("A", 2, "B", 2, "C", 1);
    private static final List<String> RANKED = List.of("X", "A", "Y", "C", "B");

    @Test
    void precisionAt5() {
        assertEquals(0.6, Metrics.precisionAt(RANKED, GRADES, 5), 0.001);
    }

    @Test
    void precisionDividesByKEvenWithFewerResults() {
        assertEquals(0.2, Metrics.precisionAt(List.of("A"), GRADES, 5), 0.001);
    }

    @Test
    void recallAt5AndAt2() {
        assertEquals(1.0, Metrics.recallAt(RANKED, GRADES, 5), 0.001);
        assertEquals(1.0 / 3, Metrics.recallAt(RANKED, GRADES, 2), 0.001);
    }

    @Test
    void reciprocalRankOfFirstRelevantPage() {
        assertEquals(0.5, Metrics.reciprocalRank(RANKED, GRADES), 0.001);
        assertEquals(0.0, Metrics.reciprocalRank(List.of("X", "Y"), GRADES), 0.001);
    }

    @Test
    void averagePrecisionAt5() {
        assertEquals(0.533, Metrics.averagePrecisionAt(RANKED, GRADES, 5), 0.001);
        // a relevant page that is never returned still counts in the denominator
        assertEquals((1.0 + 2.0 / 2) / 3, Metrics.averagePrecisionAt(List.of("A", "C"), GRADES, 10), 0.001);
    }

    @Test
    void ndcgAt5MatchesHandCalculation() {
        assertEquals(0.656, Metrics.ndcgAt(RANKED, GRADES, 5), 0.001);
    }

    @Test
    void perfectRankingScoresOne() {
        assertEquals(1.0, Metrics.ndcgAt(List.of("A", "B", "C"), GRADES, 10), 0.001);
    }

    @Test
    void missingARelevantPageLowersNdcg() {
        // B is never returned, but IDCG still counts it: DCG = 2 + 1/log2(3) = 2.631, IDCG = 3.762
        assertEquals(0.699, Metrics.ndcgAt(List.of("A", "C"), GRADES, 10), 0.001);
    }
}
