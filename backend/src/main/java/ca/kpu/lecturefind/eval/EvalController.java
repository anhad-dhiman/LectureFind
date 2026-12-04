package ca.kpu.lecturefind.eval;

import ca.kpu.lecturefind.elastic.SearchMode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Evaluation endpoints.
 *
 * <pre>
 *   GET /api/eval?label=baseline&amp;mode=baseline&amp;set=dev     score every judged query (P@5, R@10, MAP@10, MRR, nDCG@10)
 *   GET /api/eval/pool?depth=15&amp;mode=baseline&amp;set=dev       top results per query, to help write the judgments
 *
 *   mode = baseline (default) | improved      set = dev (default, qrels.json) | holdout (qrels-holdout.json)
 * </pre>
 */
@RestController
@RequestMapping("/api/eval")
public class EvalController {

    private final EvalService eval;

    public EvalController(EvalService eval) {
        this.eval = eval;
    }

    @GetMapping
    public EvalReport run(@RequestParam(name = "label", defaultValue = "run") String label,
                          @RequestParam(name = "mode", defaultValue = "baseline") String mode,
                          @RequestParam(name = "set", defaultValue = "dev") String set) {
        return eval.run(label, SearchMode.parse(mode), EvalService.QuerySet.parse(set));
    }

    @GetMapping("/pool")
    public EvalReport.Pool pool(@RequestParam(name = "depth", defaultValue = "15") int depth,
                                @RequestParam(name = "mode", defaultValue = "baseline") String mode,
                                @RequestParam(name = "set", defaultValue = "dev") String set) {
        return eval.pool(Math.max(1, Math.min(depth, 50)), SearchMode.parse(mode), EvalService.QuerySet.parse(set));
    }
}
