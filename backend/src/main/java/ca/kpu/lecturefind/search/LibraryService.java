package ca.kpu.lecturefind.search;

import ca.kpu.lecturefind.elastic.PageIndexer;
import ca.kpu.lecturefind.ingest.IngestService;
import ca.kpu.lecturefind.ingest.LectureTitles;
import ca.kpu.lecturefind.store.Lecture;
import ca.kpu.lecturefind.store.LectureRepository;
import ca.kpu.lecturefind.store.PageRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Keeps the three stores in step:
 * <pre>
 *   lectures/*.pdf  --(IngestService)-->  PostgreSQL  --(PageIndexer)-->  Elasticsearch
 * </pre>
 * Runs on startup and on POST /api/reindex. PostgreSQL holds the extracted text
 * (the source of truth); Elasticsearch holds the searchable index built from it.
 */
@Service
public class LibraryService {

    private static final Logger log = LoggerFactory.getLogger(LibraryService.class);

    private final IngestService ingest;
    private final LectureRepository repository;
    private final PageIndexer indexer;
    private volatile Map<Long, Lecture> lecturesById = Map.of();
    private volatile long lastIndexMillis = -1;

    public LibraryService(IngestService ingest, LectureRepository repository, PageIndexer indexer) {
        this.ingest = ingest;
        this.repository = repository;
        this.indexer = indexer;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        try {
            reindex();
        } catch (Exception e) {
            // keep the app running so the API can report the problem; retry with POST /api/reindex
            log.error("Startup indexing failed ({}). Is Elasticsearch running? Fix it, then POST /api/reindex.", e.getMessage());
        }
    }

    /** Syncs the PDFs into PostgreSQL, then rebuilds the Elasticsearch index from PostgreSQL. */
    public synchronized ReindexReport reindex() {
        IngestService.IngestReport ingestReport = ingest.sync();
        lecturesById = repository.findAll().stream()
                .collect(Collectors.toUnmodifiableMap(Lecture::id, Function.identity()));

        long started = System.currentTimeMillis();
        List<PageRow> pages = repository.findAllPages();
        int indexed = indexer.reindexAll(pages, lecturesById);
        lastIndexMillis = System.currentTimeMillis() - started;

        log.info("Indexed {} pages from {} lectures into Elasticsearch in {} ms", indexed, lecturesById.size(), lastIndexMillis);
        return new ReindexReport(ingestReport, indexed, lastIndexMillis);
    }

    public Lecture lecture(long id) {
        return lecturesById.get(id);
    }

    /** Lectures in course order (by week number, then file name). */
    public List<Lecture> lectures() {
        Comparator<Lecture> byWeek = Comparator.comparing(
                (Lecture l) -> LectureTitles.weekNumber(l.fileName()),
                Comparator.nullsLast(Comparator.naturalOrder()));
        return lecturesById.values().stream()
                .sorted(byWeek.thenComparing(Lecture::fileName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public long lastIndexMillis() {
        return lastIndexMillis;
    }

    public IngestService ingest() {
        return ingest;
    }

    /** What POST /api/reindex did. */
    public record ReindexReport(IngestService.IngestReport ingest, int pagesIndexed, long indexMillis) {
    }
}
