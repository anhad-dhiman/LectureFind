package ca.kpu.lecturefind.store;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Database access for lectures and pages, using plain SQL through JdbcTemplate.
 *
 * Only simple lookups happen here (by id, all pages, insert, delete).
 * No searching is done in SQL.
 */
@Repository
public class LectureRepository {

    private static final RowMapper<Lecture> LECTURE_MAPPER = (rs, i) -> new Lecture(
            rs.getLong("id"),
            rs.getString("file_name"),
            rs.getString("title"),
            rs.getString("sha256"),
            rs.getInt("page_count"),
            rs.getObject("ingested_at", OffsetDateTime.class),
            rs.getInt("ingest_version"));

    private static final RowMapper<PageRow> PAGE_MAPPER = (rs, i) -> new PageRow(
            rs.getLong("id"),
            rs.getLong("lecture_id"),
            rs.getInt("page_number"),
            rs.getString("text"),
            rs.getString("slide_title"));

    private final JdbcTemplate jdbc;

    public LectureRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Lecture> findAll() {
        return jdbc.query("SELECT * FROM lecture ORDER BY file_name", LECTURE_MAPPER);
    }

    public Optional<Lecture> findById(long id) {
        return jdbc.query("SELECT * FROM lecture WHERE id = ?", LECTURE_MAPPER, id).stream().findFirst();
    }

    public Optional<Lecture> findByFileName(String fileName) {
        return jdbc.query("SELECT * FROM lecture WHERE file_name = ?", LECTURE_MAPPER, fileName).stream().findFirst();
    }

    /**
     * Inserts a lecture and all of its pages. Call inside a transaction.
     *
     * @param slideTitles one heading per page, same order as pageTexts
     * @param ingestVersion version of the ingest code, stored so older lectures can be re-extracted
     */
    public long insert(String fileName, String title, String sha256, List<String> pageTexts,
                       List<String> slideTitles, int ingestVersion) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO lecture (file_name, title, sha256, page_count, ingest_version) VALUES (?, ?, ?, ?, ?)",
                    new String[]{"id"});
            ps.setString(1, fileName);
            ps.setString(2, title);
            ps.setString(3, sha256);
            ps.setInt(4, pageTexts.size());
            ps.setInt(5, ingestVersion);
            return ps;
        }, keys);
        long lectureId = keys.getKey().longValue();

        List<Object[]> rows = new ArrayList<>(pageTexts.size());
        for (int i = 0; i < pageTexts.size(); i++) {
            String slideTitle = i < slideTitles.size() && slideTitles.get(i) != null ? slideTitles.get(i) : "";
            rows.add(new Object[]{lectureId, i + 1, pageTexts.get(i), slideTitle});
        }
        jdbc.batchUpdate("INSERT INTO page (lecture_id, page_number, text, slide_title) VALUES (?, ?, ?, ?)", rows);
        return lectureId;
    }

    /** Deletes a lecture; its pages are removed by ON DELETE CASCADE. */
    public void delete(long id) {
        jdbc.update("DELETE FROM lecture WHERE id = ?", id);
    }

    /** All non-empty pages, in a stable order, ready to be indexed. */
    public List<PageRow> findAllPages() {
        return jdbc.query(
                "SELECT p.id, p.lecture_id, p.page_number, p.text, p.slide_title FROM page p "
                        + "JOIN lecture l ON l.id = p.lecture_id "
                        + "WHERE p.text <> '' ORDER BY l.file_name, p.page_number",
                PAGE_MAPPER);
    }

    public Optional<PageRow> findPage(long pageId) {
        return jdbc.query("SELECT id, lecture_id, page_number, text, slide_title FROM page WHERE id = ?",
                PAGE_MAPPER, pageId).stream().findFirst();
    }
}
