package com.developercareeros.api.resume.service;

import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.resume.domain.ResumeFileFormat;
import com.developercareeros.api.resume.web.PayloadTooLargeException;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumeUploadValidatorTests {
    private final ResumeUploadProperties properties = new ResumeUploadProperties();
    private final ResumeUploadValidator validator = new ResumeUploadValidator(properties);

    @Test
    void acceptsPdfAndNormalizesPathLikeFilename() {
        var result = validator.validate("C:\\fakepath\\Resume.PDF", pdfBytes());

        assertThat(result.format()).isEqualTo(ResumeFileFormat.PDF);
        assertThat(result.filename()).isEqualTo("Resume.PDF");
        assertThat(result.mediaType()).isEqualTo("application/pdf");
    }

    @Test
    void acceptsDocxZipWithRequiredOfficeParts() throws IOException {
        var result = validator.validate("resume.docx", docxBytes());

        assertThat(result.format()).isEqualTo(ResumeFileFormat.DOCX);
        assertThat(result.mediaType()).isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    }

    @Test
    void rejectsEmptyUnsupportedAndSignatureMismatchedFiles() {
        assertThatThrownBy(() -> validator.validate("resume.pdf", new byte[0]))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> validator.validate("resume.doc", new byte[]{1, 2, 3}))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> validator.validate("resume.pdf", "not a pdf".getBytes()))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> validator.validate("resume.docx", "PKnot-a-zip".getBytes()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsMalformedPdfWithoutRequiredStructuralMarkers() {
        assertThatThrownBy(() -> validator.validate(
                "resume.pdf",
                "%PDF-1.7\nnot a real pdf\n%%EOF".getBytes()
        )).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsDuplicateRequiredDocxEntries() throws IOException {
        assertThatThrownBy(() -> validator.validate("resume.docx", duplicateEntryZipBytes()))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo("INVALID_RESUME_CONTENT"));
    }

    @Test
    void rejectsMalformedRequiredDocxXmlAndDtds() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<!DOCTYPE document [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><document>&xxe;</document>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("_rels/.rels"));
            zip.write("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\" TargetMode=\"Internal\"/></Relationships>".getBytes());
            zip.closeEntry();
        }
        assertThatThrownBy(() -> validator.validate("resume.docx", bytes.toByteArray()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsZipExpansionAboveLimit() throws IOException {
        byte[] expanded = new byte[11 * 1024 * 1024];
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types/>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(expanded);
            zip.closeEntry();
        }
        assertThatThrownBy(() -> validator.validate("resume.docx", bytes.toByteArray()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsDocxWithWrongMainDocumentNamespace() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("_rels/.rels"));
            zip.write("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<document xmlns=\"urn:not-wordprocessingml\"><body/></document>".getBytes());
            zip.closeEntry();
        }
        assertThatThrownBy(() -> validator.validate("resume.docx", bytes.toByteArray()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsDocxWithoutOfficeDocumentRelationship() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("_rels/.rels"));
            zip.write("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"urn:other\" Target=\"word/document.xml\"/></Relationships>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body/></w:document>".getBytes());
            zip.closeEntry();
        }
        assertThatThrownBy(() -> validator.validate("resume.docx", bytes.toByteArray()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsPdfAbovePageLimit() throws Exception {
        try (PDDocument document = new PDDocument()) {
            for (int index = 0; index < 101; index++) {
                document.addPage(new PDPage());
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            document.save(bytes);
            assertThatThrownBy(() -> validator.validate("resume.pdf", bytes.toByteArray()))
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test
    void enforcesConfiguredSizeLimit() {
        properties.setMaxSize(DataSize.ofBytes(5));
        var limitedValidator = new ResumeUploadValidator(properties);

        assertThatThrownBy(() -> limitedValidator.validate("resume.pdf", "%PDF-1.7".getBytes()))
                .isInstanceOf(PayloadTooLargeException.class);
    }

    private static byte[] docxBytes() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("_rels/.rels"));
            zip.write("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\" TargetMode=\"Internal\"/></Relationships>".getBytes());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p/></w:body></w:document>".getBytes());
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static byte[] duplicateEntryZipBytes() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        List<ZipFixtureEntry> entries = new ArrayList<>();
        try (DataOutputStream zip = new DataOutputStream(bytes)) {
            addStoredEntry(zip, entries, "[Content_Types].xml", "<Types/>");
            addStoredEntry(zip, entries, "[Content_Types].xml", "<Types/>");
            int centralDirectoryOffset = bytes.size();
            for (ZipFixtureEntry entry : entries) {
                writeCentralDirectoryEntry(zip, entry);
            }
            int centralDirectorySize = bytes.size() - centralDirectoryOffset;
            writeLittleEndianInt(zip, 0x06054b50);
            writeLittleEndianShort(zip, 0);
            writeLittleEndianShort(zip, 0);
            writeLittleEndianShort(zip, entries.size());
            writeLittleEndianShort(zip, entries.size());
            writeLittleEndianInt(zip, centralDirectorySize);
            writeLittleEndianInt(zip, centralDirectoryOffset);
            writeLittleEndianShort(zip, 0);
        }
        return bytes.toByteArray();
    }

    private static void addStoredEntry(
            DataOutputStream zip,
            List<ZipFixtureEntry> entries,
            String name,
            String content
    ) throws IOException {
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        byte[] contentBytes = content.getBytes(StandardCharsets.UTF_8);
        CRC32 crc = new CRC32();
        crc.update(contentBytes);
        int offset = entries.stream().mapToInt(ZipFixtureEntry::recordSize).sum();
        ZipFixtureEntry entry = new ZipFixtureEntry(
                nameBytes, contentBytes, crc.getValue(), offset
        );
        writeLittleEndianInt(zip, 0x04034b50);
        writeLittleEndianShort(zip, 20);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianShort(zip, ZipEntry.STORED);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianInt(zip, entry.crc());
        writeLittleEndianInt(zip, contentBytes.length);
        writeLittleEndianInt(zip, contentBytes.length);
        writeLittleEndianShort(zip, nameBytes.length);
        writeLittleEndianShort(zip, 0);
        zip.write(nameBytes);
        zip.write(contentBytes);
        entries.add(entry);
    }

    private static void writeCentralDirectoryEntry(
            DataOutputStream zip,
            ZipFixtureEntry entry
    ) throws IOException {
        writeLittleEndianInt(zip, 0x02014b50);
        writeLittleEndianShort(zip, 20);
        writeLittleEndianShort(zip, 20);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianShort(zip, ZipEntry.STORED);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianInt(zip, entry.crc());
        writeLittleEndianInt(zip, entry.content().length);
        writeLittleEndianInt(zip, entry.content().length);
        writeLittleEndianShort(zip, entry.name().length);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianShort(zip, 0);
        writeLittleEndianInt(zip, 0);
        writeLittleEndianInt(zip, entry.offset());
        zip.write(entry.name());
    }

    private static void writeLittleEndianShort(DataOutputStream output, int value)
            throws IOException {
        output.writeByte(value & 0xff);
        output.writeByte((value >>> 8) & 0xff);
    }

    private static void writeLittleEndianInt(DataOutputStream output, long value)
            throws IOException {
        output.writeByte((int) value & 0xff);
        output.writeByte((int) (value >>> 8) & 0xff);
        output.writeByte((int) (value >>> 16) & 0xff);
        output.writeByte((int) (value >>> 24) & 0xff);
    }

    private record ZipFixtureEntry(byte[] name, byte[] content, long crc, int offset) {
        private int recordSize() {
            return 30 + name.length + content.length;
        }
    }

    private static byte[] pdfBytes() {
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            document.save(bytes);
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }
}
