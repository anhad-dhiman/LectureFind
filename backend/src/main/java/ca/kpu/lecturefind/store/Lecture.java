package ca.kpu.lecturefind.store;

import java.time.OffsetDateTime;

/** A lecture PDF stored in the database. */
public record Lecture(long id, String fileName, String title, String sha256, int pageCount, OffsetDateTime ingestedAt) {
}
