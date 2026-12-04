package ca.kpu.lecturefind.elastic;

import ca.kpu.lecturefind.store.PageRow;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PageFeaturesTest {

    @Test
    void coverOutlineAndContent() {
        assertEquals("cover", PageFeatures.kind(1, "Index Construction and Compression"));
        assertEquals("outline", PageFeatures.kind(2, "Outline"));
        assertEquals("outline", PageFeatures.kind(3, "Recap of last class"));
        assertEquals("outline", PageFeatures.kind(39, "References:"));
        assertEquals("content", PageFeatures.kind(37, "Vocabulary vs. collection size"));
        assertEquals("content", PageFeatures.kind(38, "Summary - vector space ranking"));
    }

    @Test
    void identicalAndNearIdenticalPagesShareAGroup() {
        List<PageRow> pages = List.of(
                page(1, 7, 5, "Precision vs Recall Precision : Fraction of retrieved docs that are relevant Recall : Fraction of relevant docs retrieved"),
                page(2, 7, 6, "Precision vs Recall Precision : Fraction of retrieved docs that are relevant Recall : Fraction of relevant docs retrieved Review"),
                page(3, 7, 7, "Google Analytics"),
                page(4, 7, 8, "Something completely different about tokenization"),
                page(5, 7, 9, "Google Analytics"),
                page(6, 8, 1, "Google Analytics"));
        Map<Long, String> groups = PageFeatures.dupGroups(pages);
        assertEquals(groups.get(1L), groups.get(2L));      // animation build: one extra word
        assertNotEquals(groups.get(2L), groups.get(3L));
        assertEquals(groups.get(3L), groups.get(5L));      // same words, same lecture, not adjacent
        assertNotEquals(groups.get(5L), groups.get(6L));   // same words but another lecture
        assertEquals("4", groups.get(4L));
    }

    private static PageRow page(long id, long lectureId, int number, String text) {
        return new PageRow(id, lectureId, number, text, "");
    }
}
