package ca.kpu.lecturefind.eval;

/**
 * One relevance judgment: how useful a page is for a query.
 *
 * Pages are identified by file name + page number, not by database id, because
 * ids are regenerated every time the database is wiped and re-ingested.
 *
 * @param fileName lecture PDF, e.g. "3.pdf"
 * @param page     1-based page number inside the PDF
 * @param grade    2 = answers the query, 1 = related / partly useful (unlisted pages count as 0)
 */
public record Judgment(String fileName, int page, int grade) {

    public String key() {
        return EvalQuery.key(fileName, page);
    }
}
