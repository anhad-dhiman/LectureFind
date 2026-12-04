# Evaluation harness

Scores the search engine against hand-made relevance judgments, so every tuning
change gets a measured before/after row.

## Files

| File | What it is |
|---|---|
| `src/main/resources/eval/qrels.json` | 25 test queries (types: exact, paraphrase, question, short, multi). **Judgments are empty; fill them in.** |
| `eval/Judgment.java` | One judgment: `fileName`, `page`, `grade` (2 = answers it, 1 = related) |
| `eval/EvalQuery.java` | One query + its judgments; `key()` makes the stable page key `"3.pdf#12"` |
| `eval/Metrics.java` | P@k, R@k, reciprocal rank, nDCG@k as pure functions |
| `eval/EvalService.java` | Loads the qrels, runs each query through `SearchService`, computes metrics |
| `eval/EvalReport.java` | JSON shapes returned by the endpoints |
| `eval/EvalController.java` | `GET /api/eval` and `GET /api/eval/pool` |
| `test/.../eval/MetricsTest.java` | Checks the formulas against the hand-worked example |
| `application.yml` | New optional setting `lecturefind.eval.qrels-file` (env `QRELS_FILE`) |

Pages are identified by **file name + page number**, never by database id,
because ids change every time the database is wiped and re-ingested.

## 1. Write the judgments

1. Start the stack, then open `http://localhost:8080/api/eval/pool?depth=15`.
   For every query it lists the top 15 pages with their key (`"3.pdf#12"`), lecture title and snippet.
2. For each query, add judgments to `qrels.json`:
   ```json
   { "id": "q01", "type": "exact", "query": "inverted index",
     "judgments": [ { "fileName": "3.pdf", "page": 12, "grade": 2 },
                    { "fileName": "3.pdf", "page": 13, "grade": 1 } ] }
   ```
3. **Also browse the lecture that teaches the topic** and add relevant pages the search
   did NOT return. Otherwise the judgments favour the current engine and later
   improvements get no credit.
4. Replace or add queries freely; keep the `type` values consistent.

Queries with no judgments are skipped and listed under `unjudged` in the report.

## Baseline vs improved, dev vs holdout

Every evaluation URL takes two extra parameters:

- `mode=baseline` (default) or `mode=improved`: which ranking to evaluate. Both run in the same backend.
- `set=dev` (default, `qrels.json`) or `set=holdout` (`qrels-holdout.json`).

The final comparison is four runs:

```
GET /api/eval?label=baseline-dev&mode=baseline&set=dev
GET /api/eval?label=improved-dev&mode=improved&set=dev
GET /api/eval?label=baseline-holdout&mode=baseline&set=holdout
GET /api/eval?label=improved-holdout&mode=improved&set=holdout
```

### Held-out queries
The dev queries were looked at while choosing synonyms and boosts, so improvements on them are partly
tuned to them. The held-out queries were never looked at, so they show whether the improvements generalise.

1. Write about 5 new queries (for example 2 paraphrase, 2 question, 1 exact) and grade them by reading the lectures.
2. Save them as `src/main/resources/eval/qrels-holdout.json`, same format as `qrels.json`
   (see `qrels-holdout.example.json`). Use ids like `h01`, `h02`.
3. Rebuild, then run only the two holdout URLs above. Don't change the improved settings after looking at them.

To edit the holdout file without rebuilding, set `QRELS_HOLDOUT_FILE` the same way as `QRELS_FILE` below.

## 2. Run it

```
GET http://localhost:8080/api/eval?label=baseline
```

The report contains:
- `overall`: averages of P@5, R@10, MAP@10, MRR, nDCG@10 over judged queries
- `byType`: the same averages per query type
- `queries`: per-query metrics, the top 10 with each page's grade (`"3.pdf#12 [2]"`),
  and `missed`: grade-2 pages that did not make the top 10 (start tuning there)

Save each run's JSON (e.g. `eval-runs/01-baseline.json`) and copy `overall` into the results table.

## Editing judgments without rebuilding

By default the copy packaged inside the jar is used, so edits need a rebuild.
To edit and re-run immediately, point the backend at the file:

- **Running locally** (`mvn spring-boot:run` in `backend/`):
  `QRELS_FILE=src/main/resources/eval/qrels.json mvn spring-boot:run`
- **Docker**: add to the `backend` service in `docker-compose.yml`:
  ```yaml
      environment:
        QRELS_FILE: /data/eval/qrels.json
        QRELS_HOLDOUT_FILE: /data/eval/qrels-holdout.json
      volumes:
        - ./backend/src/main/resources/eval:/data/eval:ro
  ```

## Metric definitions

Relevant = grade >= 1 for P@k, R@k and RR. nDCG uses the grades.

- P@k = relevant in top k / k (always divided by k)
- R@k = relevant in top k / all judged relevant pages
- AP@k = mean of P@i at each rank i holding a relevant page, divided by all judged relevant pages; MAP = mean over queries
- RR = 1 / rank of the first relevant page (0 if none); MRR = mean over queries
- DCG@k = sum of grade_i / log2(i + 1); nDCG@k = DCG@k / IDCG@k, where IDCG is the
  DCG of the ideal ordering of **all** judged pages, so missed pages lower the score
