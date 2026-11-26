package ca.kpu.lecturefind.ingest;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextCleanupTest {

    @Test
    void cleanerJoinsHyphenatedLineBreaksAndRemovesBullets() {
        assertEquals("hightech search engine", TextCleaner.clean("high-\n   tech  ● search\n\n engine"));
    }

    @Test
    void boilerplateRemoverDropsRepeatedFootersAndPageNumbers() {
        List<String> pages = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            pages.add("Topic " + i + " content\nSlides by Chris Manning " + i + "\n" + i);
        }
        List<String> cleaned = BoilerplateRemover.defaults().clean(pages);
        assertEquals("Topic 3 content", cleaned.get(2).strip());
    }

    @Test
    void boilerplateRemoverKeepsLinesThatAreNotRepeated() {
        List<String> pages = List.of("Zipf's law\nfooter", "Heaps' law\nfooter", "Edit distance\nfooter",
                "Soundex\nfooter", "Tries\nfooter", "BM25\nfooter");
        List<String> cleaned = BoilerplateRemover.defaults().clean(pages);
        assertEquals("BM25", cleaned.get(5).strip());
        assertTrue(cleaned.stream().noneMatch(p -> p.contains("footer")));
    }
}
