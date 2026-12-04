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
 * Builds the Elasticsearch indexes from the pages stored in PostgreSQL.
 *
 * Two indexes are built from the same pages, so both search modes can run side by side:
 * <ul>
 *   <li><b>lecture-pages</b> (baseline): created from {@code resources/elastic/lecture-pages.json},
 *       documents exactly as before.</li>
 *   <li><b>lecture-pages-v2</b> (improved): created from {@code resources/elastic/lecture-pages-v2.json}
 *       (synonyms, question-word stopwords, BM25 with b = 0.35), with three extra fields per page:
 *       slideTitle, pageKind (cover / outline / content) and dupGroup (near-duplicate pages share one).</li>
 * </ul>
 * Every reindex starts from clean indexes, so changes to either JSON file take effect on the next
 * {@code POST /api/reindex}.
 *
 * Each PDF page becomes one document in each index:
 * <pre>
 *   { "pageId": 412, "lectureId": 9, "lectureTitle": "SEO Friendly Website",
 *     "fileName": "SEO_Friendly_Website_week9.pdf", "week": 9, "pageNumber": 25,
 *     "text": "Content Delivery and Search Spider Control Leveraging the robots.txt file ...",
 *     // improved index only:
 *     "slideTitle": "Content Delivery and Search Spider Control Leveraging the robots.txt file",
 *     "pageKind": "content", "dupGroup": "412" }
 * </pre>
 */
@Component
public class PageIndexer {

    private static final Logger log = LoggerFactory.getLogger(PageIndexer.class);
    private static final String INDEX_DEFINITION = "elastic/lecture-pages.json";
    private static final String IMPROVED_INDEX_DEFINITION = "elastic/lecture-pages-v2.json";
    private static final int BATCH_SIZE = 200;

    private final ElasticClient elastic;

    public PageIndexer(ElasticClient elastic) {
        this.elastic = elastic;
    }

    /** Recreates both indexes and loads every page into them. Returns the number of pages in the baseline index. */
    public int reindexAll(List<PageRow> pages, Map<Long, Lecture> lecturesById) {
        int baseline = indexInto(elastic.index(), loadIndexDefinition(INDEX_DEFINITION), pages, lecturesById, null);

        Map<Long, String> dupGroups = PageFeatures.dupGroups(pages);
        int improved = indexInto(elastic.improvedIndex(), loadIndexDefinition(IMPROVED_INDEX_DEFINITION),
                pages, lecturesById, dupGroups);
        long groups = dupGroups.values().stream().distinct().count();
        log.info("Improved index {}: {} pages, {} after collapsing near-duplicates", elastic.improvedIndex(), improved, groups);
        return baseline;
    }

    /**
     * @param dupGroups null for the baseline index; for the improved index, the duplicate group of each page
     */
    private int indexInto(String index, String definition, List<PageRow> pages, Map<Long, Lecture> lecturesById,
                          Map<Long, String> dupGroups) {
        elastic.recreateIndex(index, definition);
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
                if (dupGroups != null) {
                    String slideTitle = page.slideTitle() == null ? "" : page.slideTitle();
                    doc.put("slideTitle", slideTitle);
                    doc.put("pageKind", PageFeatures.kind(page.pageNumber(), slideTitle));
                    doc.put("dupGroup", dupGroups.getOrDefault(page.id(), String.valueOf(page.id())));
                }
                batch.put(String.valueOf(page.id()), doc);
            }
            List<String> errors = elastic.bulkIndex(index, batch);
            if (!errors.isEmpty()) {
                log.warn("{}: {} pages failed to index, first error: {}", index, errors.size(), errors.get(0));
            }
            indexed += batch.size() - errors.size();
        }
        return indexed;
    }

    private static String loadIndexDefinition(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Missing " + path, e);
        }
    }
}
