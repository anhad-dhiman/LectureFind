# Improved ranking (mode=improved)

LectureFind now has two ranking modes that run side by side in the same app:

| | Baseline | Improved |
|---|---|---|
| Elasticsearch index | `lecture-pages` (unchanged) | `lecture-pages-v2` |
| Query | `match` on text, plain BM25 | the six changes below |
| API | `/api/search?q=...&mode=baseline` (default) | `/api/search?q=...&mode=improved` |
| UI | Baseline toggle | Improved toggle (default) |
| Evaluation | `/api/eval?label=baseline&mode=baseline` | `/api/eval?label=improved&mode=improved` |

Both indexes are built from the same PostgreSQL pages on every reindex, so the two modes see exactly
the same text. The baseline path is the original code, so its scores stay comparable with the saved baseline.

## The six changes

### 1. Course synonyms (biggest effect)
Students and lecture slides use different words for the same idea: "comes first" vs "ranking",
"less space" vs "compression", "measuring" vs "evaluation", "words" vs "terms". A search-time synonym list
(`lecture_synonyms` in `lecture-pages-v2.json`) expands the query with the course's own terms.
This is query expansion with hand-built equivalence classes (lecture 2, slide 19) using Elasticsearch's
synonym token filter (week 11, slide 25). Synonyms are applied only to the query, not to the indexed text.

### 2. Shorter-page advantage reduced (BM25 b = 0.35)
BM25's length normalisation (parameter b, default 0.75) favours short pages. On slides that means
image-only pages with one title line ("Google Analytics" x4) and cover slides outrank the slides that explain
the topic. Lowering b to 0.35 in the improved index (`similarity.lecture_bm25`) reduces that advantage.
This is how we penalise short, picture-heavy pages.

### 3. Question words removed (question_stop)
Elasticsearch's English stopword list keeps "how", "what", "which", "does", "why". In a question they carry
no topic, but they still match pages that happen to contain them. A second stop filter removes them
(and "explain", "define", "difference", "between") from the query.

### 4. Pages matching most of the query get a boost
An optional `should` clause matches the text again with `minimum_should_match: 75%` and boost 0.5,
so a page containing most of the query terms scores up to 1.5x. Pages matching fewer terms still appear,
just lower. This is the "docs containing many query terms" idea from lecture 5, slide 11, as a boost
rather than a filter, so recall is not lost.

### 5. Slide titles (small boost)
During ingest, each slide's heading (the text before its first bullet) is stored in `page.slide_title`
and indexed as `slideTitle`. The query searches it with weight 0.25 next to the text (`multi_match`,
`most_fields`). A larger weight made results worse in testing: titles are very short, so a single shared word
("Root Domains" for "root form") outweighed the slide body, and some SEO titles repeat on 7-8 slides.

### 6. Cover/outline slides halved and near-duplicates collapsed
- `pageKind`: page 1 of each lecture is "cover"; slides headed Outline, Plan, Recap, This class/chapter,
  References and similar are "outline". A `function_score` multiplies their score by 0.5, because they list
  topics without explaining them. The UI shows a "cover slide x0.5" badge.
- `dupGroup`: consecutive pages in a lecture whose word sets overlap at least 80% (animation builds), or that
  have exactly the same words (repeated slides), share a group. `collapse` on `dupGroup` shows only the best
  page of each group, so one slide does not take several result positions.

## Where the code is

| Change | Files |
|---|---|
| Slide titles at ingest | `ingest/LectureTitles.slideTitle`, `ingest/IngestService` (INGEST_VERSION 2), `schema.sql`, `store/*` |
| Second index | `resources/elastic/lecture-pages-v2.json`, `elastic/PageIndexer`, `elastic/PageFeatures` |
| Improved query | `elastic/SearchService.buildImprovedRequest`, `elastic/SearchMode` |
| Mode switch | `web/SearchController`, `eval/EvalController`, `eval/EvalService` |
| Readable score breakdown | `elastic/ExplainParser.termOf` (synonyms show as "ir \| inform") |
| Frontend | `App.jsx` (toggle), `components/ResultCard.jsx` (slide title, penalty badge), `api.js`, `styles.css` |

## Tuning values (all in two places)
- `lecture-pages-v2.json`: synonym list, question stopwords, `b` and `k1`.
- `SearchService`: `SLIDE_TITLE_BOOST` (0.25), `MOST_TERMS` (75%), `MOST_TERMS_BOOST` (0.5), `COVER_OUTLINE_PENALTY` (0.5).

After changing either, rebuild the backend; startup rebuilds both indexes.

## How the values were chosen
Before writing the Java, the changes were tried in an offline simulation (Python BM25 over the same lecture
text, scored against `qrels.json`). The simulation is approximate (different PDF text extraction, simplified
synonym scoring), so the real numbers come from `/api/eval`. Simulated nDCG@10 on the 15 dev queries:

| Version | nDCG@10 | Paraphrase nDCG@10 |
|---|---|---|
| Baseline | 0.60 | 0.30 |
| Slide titles at weight 3 alone | 0.49 | 0.19 |
| Synonyms alone | 0.69 | 0.52 |
| b = 0.35 alone | 0.63 | 0.30 |
| All six changes (titles at 0.25) | 0.74 | 0.52 |

The synonyms and the boosts were chosen while looking at the dev queries, so the dev-set improvement is
partly tuned to those queries. The held-out queries (`set=holdout`) are the honest check.
