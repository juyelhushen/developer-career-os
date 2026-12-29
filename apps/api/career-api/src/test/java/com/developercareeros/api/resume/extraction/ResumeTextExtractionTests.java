package com.developercareeros.api.resume.extraction;

import com.developercareeros.api.resume.domain.ResumeFileFormat;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumeTextExtractionTests {
    private final PdfBoxResumeTextExtractor pdfExtractor = new PdfBoxResumeTextExtractor();
    private final PoiResumeTextExtractor poiExtractor = new PoiResumeTextExtractor();

    @Test
    void extractsPdfTextWithPageBoundaries() throws Exception {
        byte[] bytes;
        try (PDDocument document = new PDDocument()) {
            for (int pageIndex = 0; pageIndex < 2; pageIndex++) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(50, 700);
                    content.showText("Resume page " + (pageIndex + 1) + " text");
                    content.endText();
                }
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            bytes = output.toByteArray();
        }

        ResumeTextExtraction extraction =
                pdfExtractor.extract(ResumeFileFormat.PDF, bytes);

        assertThat(extraction.rawText()).contains("Resume page 1 text", "Resume page 2 text");
        assertThat(extraction.sections()).hasSize(2);
        assertThat(extraction.sections()).extracting("kind")
                .containsOnly("PAGE");
    }

    @Test
    void extractsDocxParagraphAndTableText() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (XWPFDocument document = new XWPFDocument()) {
            XWPFParagraph paragraph = document.createParagraph();
            paragraph.createRun().setText("Jane Developer");
            var table = document.createTable();
            table.getRow(0).getCell(0).setText("Java");
            table.getRow(0).createCell().setText("PostgreSQL");
            document.write(output);
        }

        ResumeTextExtraction extraction =
                poiExtractor.extract(ResumeFileFormat.DOCX, output.toByteArray());

        assertThat(extraction.rawText()).contains("Jane Developer", "Java", "PostgreSQL");
        assertThat(extraction.sections()).isNotEmpty();
    }

    @Test
    void rejectsEmptyAndMalformedDocuments() {
        assertThatThrownBy(() ->
                pdfExtractor.extract(ResumeFileFormat.PDF, new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                poiExtractor.extract(ResumeFileFormat.DOCX, "not-a-docx".getBytes()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void detectsScannedPdfWithNoExtractableText() throws Exception {
        byte[] bytes;
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            bytes = output.toByteArray();
        }
        ResumeTextExtraction extraction =
                pdfExtractor.extract(ResumeFileFormat.PDF, bytes);

        assertThat(extraction.rawText()).isBlank();
        assertThat(extraction.sections()).hasSize(1);
    }
}
