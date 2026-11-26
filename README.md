# LectureFind

**A search engine for INFO 4105 lecture slides, built on Elasticsearch.**
INFO 4105: Search Engine Principles, Kwantlen Polytechnic University · Group 9:
Prabhjot Singh, Michael Banyard, Anhad Dhiman, Shane Lynn.

Type a topic, such as "edit distance" or "robots.txt", and LectureFind returns
the exact lecture **page** that covers it, ranked by BM25, with matching words
highlighted. The slide opens right next to the results.

![LectureFind searching for robots.txt](docs/screenshot.png)

---

## How it works

```
 lectures/*.pdf
      │  PDFBox: text of each page
      ▼
 footer removal + text cleanup  (our code: BoilerplateRemover, TextCleaner)
      │
      ▼
 PostgreSQL        lecture + page tables: the extracted text, the "source of truth"
      │  bulk index, one document per page
      ▼
 Elasticsearch     index "lecture-pages": analyzer, inverted index, BM25
      │  match query + highlight + explain
      ▼
 Spring Boot API ──► React UI (results + PDF viewer)
```

- **PDFBox** reads the text of every page.
- **Footer removal.** Lines repeated on 35% or more of a lecture's pages, such as
  "Slides modified from … Manning and Pandu Nayak", are dropped before indexing,
  so they don't pollute scores or snippets.
- **PostgreSQL** stores the cleaned page text. PDFs are hashed (SHA-256), so only new or changed files are re-extracted.
- **Elasticsearch** is rebuilt from PostgreSQL on startup and on `POST /api/reindex`.
  The analyzer, mappings and settings live in one file: [`lecture-pages.json`](backend/src/main/resources/elastic/lecture-pages.json).
- **The backend talks to Elasticsearch with plain JSON over HTTP.** Every request
  in [`ElasticClient.java`](backend/src/main/java/ca/kpu/lecturefind/elastic/ElasticClient.java)
  is one you can paste into Kibana Dev Tools.

### The analyzer (`lecture_english`)

```
"Indexing the Documents"  →  standard tokenizer  →  lowercase  →  english stopwords  →  english stemmer
                          →  [index, document]
```

The same analyzer runs on the pages when they're indexed and on the query when
you search, which is why "ranking" finds pages that say "ranked". You can try it in Kibana:

```
POST lecture-pages/_analyze
{ "analyzer": "lecture_english", "text": "Indexing the Documents" }
```

### The search request

```
POST lecture-pages/_search
{
  "size": 20,
  "query": {
    "bool": {
      "must":   { "match": { "text": { "query": "robots.txt" } } },
      "filter": [ { "term": { "lectureId": 9 } } ]
    }
  },
  "highlight": { "pre_tags": ["⟦"], "post_tags": ["⟧"],
                 "fields": { "text": { "fragment_size": 200, "number_of_fragments": 1 } } },
  "explain": true
}
```

- `must` + `match` scores pages with **BM25**, Elasticsearch's default similarity.
- `filter` only restricts results when a lecture is chosen. Filters don't change scores.
- `highlight` returns the best snippet. We use ⟦ ⟧ markers instead of HTML so the UI never injects HTML.
- `explain` returns the BM25 math for each hit. The UI's **"Why this page?"** panel shows each term's idf and its share of the score ([`ExplainParser.java`](backend/src/main/java/ca/kpu/lecturefind/elastic/ExplainParser.java)).

**Why one shard?** BM25 uses collection statistics (document frequency, average
length). With a single shard, those statistics cover all pages, so scores are
exact and easy to explain. 460 pages don't need more.

## Project structure

```
lecturefind/
├── backend/                               Spring Boot 3.5 (Java 21, Maven)
│   └── src/main/
│       ├── java/ca/kpu/lecturefind/
│       │   ├── ingest/                    PDF → cleaned page text
│       │   │   ├── PdfTextExtractor        PDFBox, one string per page
│       │   │   ├── BoilerplateRemover      repeated footer/header removal
│       │   │   ├── TextCleaner             hyphenation, bullets, whitespace
│       │   │   ├── LectureTitles           title from page 1, week from file name
│       │   │   └── IngestService           folder ↔ PostgreSQL sync (SHA-256)
│       │   ├── store/                     PostgreSQL (JdbcTemplate)
│       │   ├── elastic/                   ★ everything Elasticsearch
│       │   │   ├── ElasticClient           REST calls: create index, _bulk, _search, _analyze
│       │   │   ├── PageIndexer             PostgreSQL pages → Elasticsearch documents
│       │   │   ├── SearchService           builds the search request, reads the response
│       │   │   ├── ExplainParser           BM25 breakdown from "explain"
│       │   │   └── Highlights              highlight fragment → safe text segments
│       │   ├── search/LibraryService      startup: ingest, then index
│       │   ├── web/                       REST controller, DTOs, error handling
│       │   └── config/                    settings and beans
│       └── resources/
│           ├── application.yml
│           ├── schema.sql                  PostgreSQL tables
│           └── elastic/lecture-pages.json  ★ index settings, analyzer, mappings
├── frontend/                              React 19 + Vite
├── lectures/                              put the PDFs here (git-ignored)
└── docker-compose.yml                     Postgres, Elasticsearch, Kibana, backend, frontend
```

---

## Getting started

First, copy the lecture PDFs into `lectures/`.

### Option A: everything in Docker

```bash
docker compose up --build
```

| What | URL |
| --- | --- |
| App | http://localhost:3000 |
| API | http://localhost:8080/api/stats |
| Elasticsearch | http://localhost:9200 |
| Kibana Dev Tools | http://localhost:5601 → Menu → Dev Tools |

### Option B: local development (hot reload)

Requires Java 21, Maven 3.9+, Node 20+ and Docker.

```bash
# 1. PostgreSQL, Elasticsearch and Kibana in Docker
docker compose up -d db es kibana

# 2. backend (http://localhost:8080). Or run LectureFindApplication in IntelliJ.
cd backend
mvn spring-boot:run

# 3. frontend (http://localhost:5173), in a second terminal
cd frontend
npm install
npm run dev
```

On startup, the backend logs something like `Indexed 460 pages from 10 lectures into Elasticsearch`.
If Elasticsearch wasn't up yet, start it and call `POST /api/reindex`:

```bash
curl -X POST http://localhost:8080/api/reindex
```

### Run the tests

```bash
cd backend
mvn test
```

The tests cover the explain parser, highlight handling, the search request,
footer removal, text cleanup and title parsing. They don't need Elasticsearch
or PostgreSQL to be running.

---

## REST API

| Method | Path | Description |
| --- | --- | --- |
| GET | `/api/search?q=…&k=10&lectureId=3` | Ranked pages. `k` = number of results (max 100); `lectureId` is optional. |
| GET | `/api/lectures` | All lectures, in course-week order |
| GET | `/api/lectures/{id}/pdf` | The PDF (the frontend opens it at `#page=N`) |
| GET | `/api/pages/{id}` | Cleaned text of one page, from PostgreSQL |
| GET | `/api/stats` | Lectures, pages in the index, index size, Elasticsearch version |
| POST | `/api/reindex` | Re-scan `lectures/`, update PostgreSQL, rebuild the Elasticsearch index |

## Configuration

`backend/src/main/resources/application.yml`, with environment-variable overrides:

| Setting | Env variable | Default |
| --- | --- | --- |
| Elasticsearch URL | `ES_URL` | `http://localhost:9200` |
| Database URL | `DB_URL` | `jdbc:postgresql://localhost:5432/lecturefind` |
| DB user / password | `DB_USER` / `DB_PASSWORD` | `lecturefind` / `lecturefind` |
| PDF folder | `LECTURES_DIR` | `../lectures` |

To change how text is analyzed (stopwords, stemmer, synonyms), edit
`elastic/lecture-pages.json` and call `POST /api/reindex`. The index is rebuilt from scratch.

---

## Known limitations

- **Text inside images is not searchable.** Some topics (for example SPIMI and the
  permuterm index) appear only in slide images. This would need OCR.
- **Keyword matching only.** Questions phrased with different words than the slides may be missed.
- **Duplicate recap slides.** Recap slides repeat earlier content, so the same text can appear twice in the results.

## Roadmap

- [ ] Course synonyms ("SEO" = "search engine optimization"), "did you mean" suggestions, autocomplete
- [ ] Hybrid search: BM25 + semantic vector search (kNN), merged with reciprocal rank fusion
- [ ] Evaluation: about 25 test questions; Precision@5 and MRR for keyword, semantic and hybrid search

## References

- Manning, Raghavan & Schütze (2008). *Introduction to Information Retrieval*. Cambridge University Press.
- Robertson & Zaragoza (2009). The probabilistic relevance framework: BM25 and beyond.
- Callan, J. P. (1994). Passage-level evidence in document retrieval. *SIGIR '94*.
- Thakur et al. (2021). BEIR: A heterogeneous benchmark for zero-shot evaluation of information retrieval models. *NeurIPS*.
- Elastic. *Elasticsearch Reference* documentation.
