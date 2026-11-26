package ca.kpu.lecturefind.ingest;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Extracts the raw text of every page of a PDF with Apache PDFBox.
 *
 * This is the only third-party piece in the pipeline, and it only reads text
 * out of the file. Tokenizing, indexing and ranking are all our own code.
 */
@Component
public class PdfTextExtractor {

    /** Returns one string per page, in page order, with line breaks preserved. */
    public List<String> extractPages(File pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true); // read slide text top-to-bottom, left-to-right
            int pageCount = document.getNumberOfPages();
            List<String> pages = new ArrayList<>(pageCount);
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                pages.add(stripper.getText(document));
            }
            return pages;
        }
    }
}
