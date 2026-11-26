package ca.kpu.lecturefind.elastic;

import ca.kpu.lecturefind.ingest.LectureTitles;
import ca.kpu.lecturefind.store.Lecture;
import ca.kpu.lecturefind.store.PageRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the Elasticsearch index from the pages stored in PostgreSQL.
 *
 * Every reindex starts from a clean index created from
 * {@code resources/elastic/lecture-pages.json} (settings, analyzer, mappings),
 * so changes to that file, such as adding synonyms, take effect on the next
 * {@code POST /api/reindex}.
 *
 * Each PDF page becomes one Elasticsearch document:
 * <pre>
 *   { "pageId": 412, "lectureId": 9, "lectureTitle": "SEO Friendly Website",
 *     "fileName": "SEO_Friendly_Website_week9.pdf", "week": 9, "pageNumber": 25,
 *     "text": "Content Delivery and Search Spider Control Leveraging the robots.txt file ..." }
 * </pre>
 */
@Component
public class PageIndexer {

    private static final Logger log = LoggerFactory.getLogger(PageIndexer.class);
    private static final String INDEX_DEFINITION = "elastic/lecture-pages.json";
    private static final int BATCH_SIZE = 200;

    private final ElasticClient elastic;

    public PageIndexer(ElasticClient elastic) {
        this.elastic = elastic;
    }

    /** Recreates the index and loads every page into it. Returns the number of pages indexed. */
    public int reindexAll(List<PageRow> pages, Map<Long, Lecture> lecturesById) {
        elastic.recreateIndex(loadIndexDefinition());

        int indexed = 0;
        for (int start = 0; start < pages.size(); start += BATCH_SIZE) {
            Map<String, Map<String, Object>> batch = new LinkedHashMap<>();
            for (PageRow page : pages.subList(start, Math.min(start + BATCH_SIZE, pages.size()))) {
                Lecture lecture = lecturesById.get(page.lectureId());
                if (lecture == null) {
                    continue;
                }
                Map<String, Object> doc = new LinkedHashMap<>();
                doc.put("pageId", page.id());
                doc.put("lectureId", lecture.id());
                doc.put("lectureTitle", lecture.title());
                doc.put("fileName", lecture.fileName());
                doc.put("week", LectureTitles.weekNumber(lecture.fileName()));
                doc.put("pageNumber", page.pageNumber());
                doc.put("text", page.text());
                batch.put(String.valueOf(page.id()), doc);
            }
            List<String> errors = elastic.bulkIndex(batch);
            if (!errors.isEmpty()) {
                log.warn("{} pages failed to index, first error: {}", errors.size(), errors.get(0));
            }
            indexed += batch.size() - errors.size();
        }
        return indexed;
    }

    private static String loadIndexDefinition() {
        try {
            return new ClassPathResource(INDEX_DEFINITION).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Missing " + INDEX_DEFINITION, e);
        }
    }
}
