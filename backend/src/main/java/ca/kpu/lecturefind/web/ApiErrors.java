package ca.kpu.lecturefind.web;

import ca.kpu.lecturefind.web.ApiDtos.ErrorDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

/** Turns Elasticsearch connection problems into clear API errors instead of stack traces. */
@RestControllerAdvice
public class ApiErrors {

    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    /** Elasticsearch is not running or not reachable. */
    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<ErrorDto> elasticDown(ResourceAccessException e) {
        log.warn("Elasticsearch not reachable: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErrorDto("Elasticsearch is not reachable. Start it with: docker compose up -d es"));
    }

    /** The index does not exist yet (for example, startup indexing failed). */
    @ExceptionHandler(HttpClientErrorException.NotFound.class)
    public ResponseEntity<ErrorDto> indexMissing(HttpClientErrorException.NotFound e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErrorDto("The search index does not exist yet. Call POST /api/reindex."));
    }

    /** Elasticsearch rejected a request (for example, a mistake in lecture-pages.json). */
    @ExceptionHandler(HttpClientErrorException.class)
    public ResponseEntity<ErrorDto> elasticRejected(HttpClientErrorException e) {
        log.warn("Elasticsearch rejected a request: {}", e.getResponseBodyAsString());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorDto("Elasticsearch error: " + e.getResponseBodyAsString()));
    }
}
