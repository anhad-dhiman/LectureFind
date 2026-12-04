import { useEffect, useRef, useState } from 'react';
import { getLectures, getStats, search } from './api.js';
import ResultCard from './components/ResultCard.jsx';
import PdfViewer from './components/PdfViewer.jsx';

const EXAMPLES = ['inverted index', 'BM25', 'canonical url', 'edit distance', 'robots.txt', 'tf-idf weighting'];

const MODES = [
  { value: 'baseline', label: 'Baseline', hint: 'Plain BM25 on the page text (the original engine)' },
  { value: 'improved', label: 'Improved', hint: 'Synonyms, slide titles, tuned BM25, cover/outline penalty, duplicates collapsed' },
];

function readUrl() {
  const params = new URLSearchParams(window.location.search);
  return {
    q: params.get('q') ?? '',
    lecture: params.get('lecture') ?? '',
    mode: params.get('mode') === 'baseline' ? 'baseline' : 'improved',
  };
}

export default function App() {
  const initial = readUrl();
  const [query, setQuery] = useState(initial.q);
  const [lectureId, setLectureId] = useState(initial.lecture);
  const [mode, setMode] = useState(initial.mode);
  const [result, setResult] = useState(null);
  const [selected, setSelected] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [lectures, setLectures] = useState([]);
  const [stats, setStats] = useState(null);
  const inputRef = useRef(null);

  // lecture list and index statistics, once
  useEffect(() => {
    getLectures().then(setLectures).catch(() => setError('Cannot reach the backend. Is it running on port 8080?'));
    getStats()
      .then(setStats)
      .catch((e) => setError(e.message));
  }, []);

  // search as you type (debounced), cancelling requests that are no longer needed
  useEffect(() => {
    const q = query.trim();
    const params = new URLSearchParams();
    if (q) params.set('q', q);
    if (lectureId) params.set('lecture', lectureId);
    if (mode !== 'improved') params.set('mode', mode);
    const qs = params.toString();
    window.history.replaceState(null, '', qs ? `?${qs}` : window.location.pathname);

    if (!q) {
      setResult(null);
      setSelected(null);
      return undefined;
    }
    const controller = new AbortController();
    const timer = setTimeout(() => {
      setLoading(true);
      search(q, { k: 20, lectureId: lectureId || null, mode, signal: controller.signal })
        .then((res) => {
          setResult(res);
          setSelected(res.hits[0] ?? null);
          setError('');
        })
        .catch((e) => {
          if (e.name !== 'AbortError') setError(e.message);
        })
        .finally(() => setLoading(false));
    }, 250);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, lectureId, mode]);

  // keyboard: "/" focuses the search box, arrow keys move through results
  useEffect(() => {
    function onKey(e) {
      if (e.key === '/' && document.activeElement !== inputRef.current) {
        e.preventDefault();
        inputRef.current?.focus();
        return;
      }
      if (!result?.hits.length || (e.key !== 'ArrowDown' && e.key !== 'ArrowUp')) return;
      if (document.activeElement?.tagName === 'SELECT') return;
      e.preventDefault();
      const index = result.hits.findIndex((h) => h.pageId === selected?.pageId);
      const next = e.key === 'ArrowDown' ? Math.min(index + 1, result.hits.length - 1) : Math.max(index - 1, 0);
      setSelected(result.hits[next]);
      document.getElementById(`hit-${result.hits[next].pageId}`)?.scrollIntoView({ block: 'nearest' });
    }
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [result, selected]);

  const hasQuery = query.trim().length > 0;

  return (
    <div className={`app ${hasQuery ? 'app--searching' : ''}`}>
      <header className="masthead">
        <div className="brand">
          <h1>
            Lecture<span>Find</span>
          </h1>
          <p>INFO 4105 · Search Engine Principles</p>
        </div>

        <form className="searchbar" onSubmit={(e) => e.preventDefault()} role="search">
          <input
            ref={inputRef}
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search every lecture slide…  (press / to focus)"
            aria-label="Search lectures"
            autoFocus
          />
          <select value={lectureId} onChange={(e) => setLectureId(e.target.value)} aria-label="Filter by lecture">
            <option value="">All lectures</option>
            {lectures.map((l) => (
              <option key={l.id} value={l.id}>
                {l.week ? `Week ${l.week} · ` : ''}
                {l.title}
              </option>
            ))}
          </select>
        </form>

        <div className="modes" role="radiogroup" aria-label="Ranking">
          {MODES.map((m) => (
            <button
              key={m.value}
              type="button"
              role="radio"
              aria-checked={mode === m.value}
              className={`modes__option ${mode === m.value ? 'modes__option--on' : ''}`}
              title={m.hint}
              onClick={() => setMode(m.value)}
            >
              {m.label}
            </button>
          ))}
        </div>
      </header>

      {error && <div className="error">{error}</div>}

      {!hasQuery && (
        <section className="welcome">
          <p className="welcome__lead">Find the exact slide where a topic is covered, across the whole course.</p>
          <div className="chips">
            {EXAMPLES.map((ex) => (
              <button key={ex} type="button" className="chip" onClick={() => setQuery(ex)}>
                {ex}
              </button>
            ))}
          </div>
          {stats && (
            <dl className="stats">
              <div>
                <dt>Lectures</dt>
                <dd>{stats.lectures}</dd>
              </div>
              <div>
                <dt>Pages indexed</dt>
                <dd>{stats.pages}</dd>
              </div>
              <div>
                <dt>Index size</dt>
                <dd>{stats.indexSizeKb} KB</dd>
              </div>
              <div>
                <dt>Elasticsearch</dt>
                <dd>{stats.elasticsearchVersion}</dd>
              </div>
            </dl>
          )}
        </section>
      )}

      {hasQuery && result && (
        <main className="workspace">
          <section className="results" aria-live="polite">
            <p className="results__meta">
              <strong>{result.totalHits}</strong> {result.totalHits === 1 ? 'page matches' : 'pages match'} · {result.tookMs.toFixed(2)} ms ·{' '}
              <span className={`results__mode results__mode--${result.mode}`}>{result.mode}</span>
              {result.terms.length > 0 && (
                <span className="results__terms">
                  {' '}· searched for{' '}
                  {result.terms.map((t) => (
                    <code key={t}>{t}</code>
                  ))}
                </span>
              )}
              {loading && <span className="results__loading"> · updating…</span>}
            </p>

            {result.hits.length === 0 && (
              <div className="empty">
                <p>No slide contains these words.</p>
                <p className="empty__hint">
                  Words that only appear inside images (diagrams, screenshots) are not searchable yet.
                </p>
              </div>
            )}

            <ol className="results__list">
              {result.hits.map((hit, i) => (
                <ResultCard
                  key={hit.pageId}
                  hit={hit}
                  rank={i + 1}
                  idf={result.idf}
                  maxScore={result.hits[0].score}
                  active={selected?.pageId === hit.pageId}
                  onSelect={() => setSelected(hit)}
                />
              ))}
            </ol>
          </section>

          <PdfViewer hit={selected} />
        </main>
      )}
    </div>
  );
}
