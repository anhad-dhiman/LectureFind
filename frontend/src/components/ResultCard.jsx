import { useState } from 'react';

/**
 * One ranked page. Snippet segments arrive from the API already split into
 * plain and highlighted parts, so no HTML is ever injected.
 */
export default function ResultCard({ hit, rank, idf, maxScore, active, onSelect }) {
  const [showWhy, setShowWhy] = useState(false);
  const terms = Object.entries(hit.termScores);

  return (
    <li id={`hit-${hit.pageId}`} className={`card ${active ? 'card--active' : ''}`}>
      <button type="button" className="card__main" onClick={onSelect}>
        <div className="card__head">
          <span className="card__rank">{rank}</span>
          <span className="card__lecture">
            {hit.week ? <span className="card__week">Week {hit.week}</span> : null}
            {hit.lectureTitle}
          </span>
          <span className="card__page">p. {hit.pageNumber}</span>
        </div>
        {hit.slideTitle && <p className="card__slide">{hit.slideTitle}</p>}
        <p className="card__snippet">
          {hit.snippet.map((seg, i) => (seg.highlight ? <mark key={i}>{seg.text}</mark> : <span key={i}>{seg.text}</span>))}
        </p>
      </button>

      <div className="card__foot">
        <span className="card__bar" aria-hidden="true">
          <span style={{ width: `${Math.max(4, (hit.score / maxScore) * 100)}%` }} />
        </span>
        <span className="card__score">BM25 {hit.score.toFixed(2)}</span>
        {hit.penalty < 1 && (
          <span className="card__badge" title="Cover and outline slides list topics without explaining them">
            {hit.pageKind} slide ×{hit.penalty}
          </span>
        )}
        <button type="button" className="card__why" onClick={() => setShowWhy((v) => !v)} aria-expanded={showWhy}>
          {showWhy ? 'Hide' : 'Why this page?'}
        </button>
      </div>

      {showWhy && (
        <table className="why">
          <thead>
            <tr>
              <th>Term</th>
              <th>idf</th>
              <th>Contribution</th>
            </tr>
          </thead>
          <tbody>
            {terms.map(([term, score]) => (
              <tr key={term}>
                <td>
                  <code>{term}</code>
                </td>
                <td>{(idf[term] ?? 0).toFixed(2)}</td>
                <td>
                  <span className="why__bar">
                    <span style={{ width: `${Math.min(100, (score / hit.score) * hit.penalty * 100)}%` }} />
                  </span>
                  {score.toFixed(2)}
                </td>
              </tr>
            ))}
          </tbody>
          {hit.penalty < 1 && (
            <tfoot>
              <tr>
                <td colSpan={3}>
                  Total multiplied by {hit.penalty} because this is a {hit.pageKind} slide.
                </td>
              </tr>
            </tfoot>
          )}
        </table>
      )}
    </li>
  );
}
