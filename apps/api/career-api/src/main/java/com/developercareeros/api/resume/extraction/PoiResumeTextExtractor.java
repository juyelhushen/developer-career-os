package com.developercareeros.api.resume.extraction;

import com.developercareeros.api.resume.domain.ResumeFileFormat;
import com.developercareeros.api.resume.dto.ResumeTextSection;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

@Component
public class PoiResumeTextExtractor implements ResumeTextExtractor {
    @Override
    public ResumeTextExtraction extract(ResumeFileFormat format, byte[] bytes) {
        if (format == ResumeFileFormat.PDF) {
            throw new IllegalArgumentException("DOCX extractor cannot extract PDF.");
        }
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Resume file is empty.");
        }
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            List<ResumeTextSection> sections = new ArrayList<>();
            StringBuilder raw = new StringBuilder();
            int position = 0;
            for (XWPFParagraph paragraph : document.getParagraphs()) {
                String text = normalize(paragraph.getText());
                if (!text.isEmpty()) {
                    position++;
                    raw.append(text).append('\n');
                    sections.add(new ResumeTextSection("PARAGRAPH", position, text));
                }
            }
            for (XWPFTable table : document.getTables()) {
                for (XWPFTableRow row : table.getRows()) {
                    String rowText = row.getTableCells().stream()
                            .map(cell -> normalize(cell.getText()))
                            .filter(text -> !text.isEmpty())
                            .collect(java.util.stream.Collectors.joining(" | "));
                    if (!rowText.isEmpty()) {
                        position++;
                        raw.append(rowText).append('\n');
                        sections.add(new ResumeTextSection("TABLE_ROW", position, rowText));
                    }
                }
            }
            if (sections.isEmpty()) {
                throw new IllegalArgumentException("DOCX document contains no readable text.");
            }
            return new ResumeTextExtraction(raw.toString().trim(), sections, position);
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("The DOCX document could not be read.", exception);
        }
    }

    private static String normalize(String text) {
        return text == null ? "" : text.replace('\r', '\n').trim();
    }
}
