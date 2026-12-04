// Small wrapper around the LectureFind REST API.

async function getJson(url, options) {
  const response = await fetch(url, options);
  if (!response.ok) {
    // the backend explains problems (e.g. Elasticsearch down) as {"error": "..."}
    const body = await response.json().catch(() => null);
    throw new Error(body?.error ?? `${response.status} ${response.statusText}`);
  }
  return response.json();
}

/**
 * mode: 'baseline' (plain BM25, the original engine) or 'improved'
 * (synonyms, slide titles, tuned BM25, cover/outline penalty, duplicates collapsed).
 */
export function search(query, { k = 10, lectureId = null, mode = 'improved', signal } = {}) {
  const params = new URLSearchParams({ q: query, k: String(k), mode });
  if (lectureId) params.set('lectureId', String(lectureId));
  return getJson(`/api/search?${params}`, { signal });
}

export const getLectures = () => getJson('/api/lectures');
export const getStats = () => getJson('/api/stats');
export const reindex = () => getJson('/api/reindex', { method: 'POST' });

/**
 * URL of a lecture PDF opened at a page. Browsers' built-in PDF viewers understand
 * #page=N; navpanes=0 hides the thumbnail sidebar so the slide gets the space.
 */
export const pdfUrl = (lectureId, page) => `/api/lectures/${lectureId}/pdf#page=${page}&navpanes=0`;
