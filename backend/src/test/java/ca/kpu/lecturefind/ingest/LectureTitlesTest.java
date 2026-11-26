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
}
