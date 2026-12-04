package ca.kpu.lecturefind.web;

import ca.kpu.lecturefind.elastic.ElasticClient;
import ca.kpu.lecturefind.elastic.SearchMode;
import ca.kpu.lecturefind.elastic.SearchService;
import ca.kpu.lecturefind.ingest.LectureTitles;
import ca.kpu.lecturefind.search.LibraryService;
import ca.kpu.lecturefind.store.Lecture;
import ca.kpu.lecturefind.store.LectureRepository;
import ca.kpu.lecturefind.web.ApiDtos.LectureDto;
import ca.kpu.lecturefind.web.ApiDtos.PageDto;
import ca.kpu.lecturefind.web.ApiDtos.SearchResponse;
import ca.kpu.lecturefind.web.ApiDtos.StatsDto;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * REST API.
 *
 * <pre>
 *   GET  /api/search?q=inverted+index&amp;k=10&amp;lectureId=3&amp;mode=improved
 *                                                         ranked pages; mode=baseline (default) or improved
 *   GET  /api/lectures                                    all lectures
 *   GET  /api/lectures/{id}/pdf                           the PDF file (open at #page=N)
 *   GET  /api/pages/{id}                                  extracted text of one page
 *   GET  /api/stats                                       index statistics
 *   POST /api/reindex                                     re-scan the PDFs and rebuild the index
 * </pre>
 */
@RestController
@RequestMapping("/api")
public class SearchController {

    private final LibraryService library;
    private final SearchService searchService;
    private final ElasticClient elastic;
    private final LectureRepository repository;

    public SearchController(LibraryService library, SearchService searchService, ElasticClient elastic,
                            LectureRepository repository) {
        this.library = library;
        this.searchService = searchService;
        this.elastic = elastic;
        this.repository = repository;
    }

    @GetMapping("/search")
    public SearchResponse search(@RequestParam(name = "q", defaultValue = "") String query,
                                 @RequestParam(name = "k", defaultValue = "10") int k,
                                 @RequestParam(name = "lectureId", required = false) Long lectureId,
                                 @RequestParam(name = "mode", defaultValue = "baseline") String mode) {
        return searchService.search(query, k, lectureId, SearchMode.parse(mode));
    }

    @GetMapping("/lectures")
    public List<LectureDto> lectures() {
        return library.lectures().stream()
                .map(l -> new LectureDto(l.id(), l.title(), l.fileName(), LectureTitles.weekNumber(l.fileName()), l.pageCount()))
                .toList();
    }

    @GetMapping("/lectures/{id}/pdf")
    public ResponseEntity<Resource> pdf(@PathVariable long id) {
        Lecture lecture = library.lecture(id);
        if (lecture == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No lecture " + id);
        }
        Path dir = library.ingest().lecturesDir();
        Path file = dir.resolve(lecture.fileName()).normalize();
        // the file name comes from our own database, but check anyway that it stays inside the folder
        if (!file.startsWith(dir) || !Files.isRegularFile(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "PDF not found");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(lecture.fileName()).build().toString())
                .body(new FileSystemResource(file));
    }

    @GetMapping("/pages/{id}")
    public PageDto page(@PathVariable long id) {
        return repository.findPage(id)
                .map(p -> {
                    Lecture lecture = library.lecture(p.lectureId());
                    return new PageDto(p.id(), p.lectureId(), lecture != null ? lecture.title() : "", p.pageNumber(), p.text());
                })
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No page " + id));
    }

    @GetMapping("/stats")
    public StatsDto stats() {
        JsonNode totals = elastic.indexStats().path("_all").path("primaries");
        String version = elastic.info().path("version").path("number").asText("?");
        return new StatsDto(
                library.lectures().size(),
                totals.path("docs").path("count").asLong(),
                totals.path("store").path("size_in_bytes").asLong() / 1024,
                library.lastIndexMillis(),
                version,
                elastic.index());
    }

    @PostMapping("/reindex")
    public LibraryService.ReindexReport reindex() {
        return library.reindex();
    }
}
