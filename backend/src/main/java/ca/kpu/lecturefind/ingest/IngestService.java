package ca.kpu.lecturefind.ingest;

import ca.kpu.lecturefind.config.LectureFindProperties;
import ca.kpu.lecturefind.store.Lecture;
import ca.kpu.lecturefind.store.LectureRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Text acquisition: keeps the database in sync with the PDFs in the lectures folder.
 *
 * For each PDF: hash the file, and if it is new or changed, extract the pages,
 * remove boilerplate, clean the text and store it. PDFs that were deleted from
 * the folder are removed from the database. Unchanged files are skipped, so a
 * restart does not re-extract everything.
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    /**
     * Version of what ingest stores. Lectures stored by an older version are re-extracted on the next
     * sync even if the PDF did not change. Version 2 added slide titles.
     */
    public static final int INGEST_VERSION = 2;

    private final LectureFindProperties props;
    private final LectureRepository repository;
    private final PdfTextExtractor extractor;
    private final BoilerplateRemover boilerplateRemover;
    private final TransactionTemplate tx;

    public IngestService(LectureFindProperties props, LectureRepository repository, PdfTextExtractor extractor,
                         BoilerplateRemover boilerplateRemover, TransactionTemplate tx) {
        this.props = props;
        this.repository = repository;
        this.extractor = extractor;
        this.boilerplateRemover = boilerplateRemover;
        this.tx = tx;
    }

    public Path lecturesDir() {
        return Path.of(props.lecturesDir()).toAbsolutePath().normalize();
    }

    public IngestReport sync() {
        Path dir = lecturesDir();
        List<String> added = new ArrayList<>();
        List<String> updated = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        int unchanged = 0;

        List<Path> pdfs = listPdfs(dir);
        Set<String> seen = new HashSet<>();
        for (Path pdf : pdfs) {
            String fileName = pdf.getFileName().toString();
            seen.add(fileName);
            try {
                String sha = sha256(pdf);
                Optional<Lecture> existing = repository.findByFileName(fileName);
                if (existing.isPresent() && existing.get().sha256().equals(sha)
                        && existing.get().ingestVersion() >= INGEST_VERSION) {
                    unchanged++;
                    continue;
                }
                List<String> rawPages = extractor.extractPages(pdf.toFile());
                String title = LectureTitles.fromFirstPage(rawPages.isEmpty() ? "" : rawPages.get(0), fileName);
                List<String> withoutBoilerplate = boilerplateRemover.clean(rawPages);
                // slide titles are taken before TextCleaner, while bullets and line breaks still mark where the heading ends
                List<String> slideTitles = withoutBoilerplate.stream().map(LectureTitles::slideTitle).toList();
                List<String> cleanPages = withoutBoilerplate.stream().map(TextCleaner::clean).toList();

                tx.executeWithoutResult(status -> {
                    existing.ifPresent(l -> repository.delete(l.id()));
                    repository.insert(fileName, title, sha, cleanPages, slideTitles, INGEST_VERSION);
                });
                if (existing.isPresent() && existing.get().sha256().equals(sha)) {
                    log.info("Re-extracting {} because it was stored by ingest version {}", fileName, existing.get().ingestVersion());
                }
                (existing.isPresent() ? updated : added).add(fileName);
                log.info("Ingested {} ({} pages): {}", fileName, cleanPages.size(), title);
            } catch (Exception e) {
                failed.add(fileName);
                log.warn("Could not ingest {}: {}", fileName, e.getMessage());
            }
        }

        for (Lecture lecture : repository.findAll()) {
            if (!seen.contains(lecture.fileName())) {
                repository.delete(lecture.id());
                removed.add(lecture.fileName());
                log.info("Removed {} (file no longer in {})", lecture.fileName(), dir);
            }
        }
        return new IngestReport(dir.toString(), added, updated, removed, failed, unchanged);
    }

    private static List<Path> listPdfs(Path dir) {
        if (!Files.isDirectory(dir)) {
            log.warn("Lectures folder {} does not exist; nothing to index", dir);
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".pdf"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot list " + dir, e);
        }
    }

    private static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What a sync did, returned by POST /api/reindex. */
    public record IngestReport(String lecturesDir, List<String> added, List<String> updated,
                               List<String> removed, List<String> failed, int unchanged) {
    }
}
