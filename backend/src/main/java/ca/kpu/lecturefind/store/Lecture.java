package ca.kpu.lecturefind.store;

import java.time.OffsetDateTime;

/**
 * A lecture PDF stored in the database.
 *
 * @param ingestVersion version of the ingest code that extracted it; older lectures are re-extracted
 */
public record Lecture(long id, String fileName, String title, String sha256, int pageCount, OffsetDateTime ingestedAt,
                      int ingestVersion) {
}
