package ca.kpu.lecturefind.ingest;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LectureTitlesTest {

    @Test
    void takesTextBeforeTheCourseCode() {
        assertEquals("Index Construction and Compression",
                LectureTitles.fromFirstPage("Index Construction and Compression\n  INFO 4105\nPlan", "3.pdf"));
    }

    @Test
    void fallsBackToFirstLineThenFileName() {
        assertEquals("Some Other Course", LectureTitles.fromFirstPage("Some Other Course\nmore", "x.pdf"));
        assertEquals("SEO Friendly Website week9", LectureTitles.fromFirstPage("", "SEO_Friendly_Website_week9.pdf"));
    }

    @Test
    void readsWeekNumbersFromFileNames() {
        assertEquals(Integer.valueOf(3), LectureTitles.weekNumber("3.pdf"));
        assertEquals(Integer.valueOf(10), LectureTitles.weekNumber("4105_week10.pdf"));
        assertEquals(Integer.valueOf(9), LectureTitles.weekNumber("SEO_Friendly_Website_week9.pdf"));
        assertNull(LectureTitles.weekNumber("notes.pdf"));
    }

    @Test
    void slideTitleIsTheTextBeforeTheFirstBullet() {
        assertEquals("Inverted index", LectureTitles.slideTitle("Inverted index\n\u2022 For each term t, we must store\n"));
        assertEquals("Understanding How Vertical Results Fit into the SERPs",
                LectureTitles.slideTitle("Understanding How Vertical Results\nFit into the SERPs\n\u25CF Vertical navigation\n"));
    }

    @Test
    void slideTitleSkipsSectionMarksCreditsAndNumbers() {
        assertEquals("idf weight", LectureTitles.slideTitle("Sec. 6.2.1\nidf weight\n\u3009 dft is the document frequency\n"));
        assertEquals("Score for document-query pair", LectureTitles.slideTitle(
                "Score for document-query pair Slides Modified from Information Retrieval by Chris Manning and Pandu Nayak\nSec. 6.2\n\u3009 The log frequency weight\n"));
        assertEquals("", LectureTitles.slideTitle("12\n"));
        assertEquals("", LectureTitles.slideTitle(""));
    }
}
