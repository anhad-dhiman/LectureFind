package ca.kpu.lecturefind.store;

/**
 * One page of a lecture PDF as stored in PostgreSQL.
 *
 * @param id         database id of the page
 * @param lectureId  database id of the lecture it belongs to
 * @param pageNumber 1-based page number inside the PDF
 * @param text       cleaned page text (footers removed)
 * @param slideTitle heading of the slide (its first line), empty if none was found
 */
public record PageRow(long id, long lectureId, int pageNumber, String text, String slideTitle) {
}
