import { pdfUrl } from '../api.js';

/**
 * Shows the selected lecture PDF at the matching page, using the browser's
 * built-in PDF viewer (Chrome, Edge and Firefox support "#page=N").
 * The iframe is re-created for every new page so the viewer actually jumps.
 */
export default function PdfViewer({ hit }) {
  if (!hit) {
    return (
      <aside className="viewer viewer--empty">
        <p>Select a result to open the slide here.</p>
      </aside>
    );
  }
  const url = pdfUrl(hit.lectureId, hit.pageNumber);
  return (
    <aside className="viewer">
      <div className="viewer__bar">
        <span>
          {hit.week ? `Week ${hit.week} · ` : ''}
          {hit.lectureTitle} · page {hit.pageNumber}
        </span>
        <a href={url} target="_blank" rel="noreferrer">
          Open in new tab ↗
        </a>
      </div>
      <iframe key={`${hit.lectureId}-${hit.pageNumber}`} src={url} title={`${hit.lectureTitle}, page ${hit.pageNumber}`} />
    </aside>
  );
}
