package com.developercareeros.api.resume.extraction;

import com.developercareeros.api.resume.domain.ResumeFileFormat;
import com.developercareeros.api.resume.dto.ResumeTextSection;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfBoxResumeTextExtractor implements ResumeTextExtractor {
    @Override
    public ResumeTextExtraction extract(ResumeFileFormat format, byte[] bytes) {
        if (format == ResumeFileFormat.DOCX) {
            throw new IllegalArgumentException("PDF extractor cannot extract DOCX.");
        }
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Resume file is empty.");
        }
        try (PDDocument document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted()) {
                throw new IllegalArgumentException("Encrypted PDF is not supported.");
            }
            int pages = document.getNumberOfPages();
            if (pages == 0) {
                throw new IllegalArgumentException("PDF has no pages.");
            }
            List<ResumeTextSection> sections = new ArrayList<>();
            PDFTextStripper stripper = new PDFTextStripper();
            StringBuilder raw = new StringBuilder();
            for (int page = 1; page <= pages; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String pageText = stripper.getText(document);
                String normalized = normalize(pageText);
                raw.append(normalized).append('\n');
                sections.add(new ResumeTextSection("PAGE", page, normalized));
            }
            return new ResumeTextExtraction(raw.toString().trim(), sections, pages);
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("The PDF document could not be read.", exception);
        }
    }

    private static String normalize(String text) {
        if (text == null) return "";
        return text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("[\\t ]+\\n", "\n")
                .trim();
    }
}
