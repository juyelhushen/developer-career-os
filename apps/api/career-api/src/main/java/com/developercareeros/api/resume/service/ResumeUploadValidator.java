package com.developercareeros.api.resume.service;

import com.developercareeros.api.common.exception.BusinessException;
import com.developercareeros.api.resume.domain.ResumeFileFormat;
import com.developercareeros.api.resume.web.PayloadTooLargeException;
import org.springframework.stereotype.Component;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.xml.sax.InputSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.Locale;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.DocumentBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@Component
public class ResumeUploadValidator {
    private static final long MAX_DOCX_EXPANDED_BYTES = 64L * 1024 * 1024;
    private static final int MAX_DOCX_ENTRIES = 2_000;
    private static final long MAX_DOCX_ENTRY_BYTES = 10L * 1024 * 1024;
    private static final String OOXML_CONTENT_TYPES_NAMESPACE =
            "http://schemas.openxmlformats.org/package/2006/content-types";
    private static final String OOXML_PACKAGE_RELATIONS_NAMESPACE =
            "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String OOXML_WORD_NAMESPACE =
            "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String MAIN_DOCUMENT_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml";
    private static final String OFFICE_DOCUMENT_RELATIONSHIP =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument";

    private final ResumeUploadProperties properties;

    public ResumeUploadValidator(ResumeUploadProperties properties) {
        this.properties = properties;
    }

    public long getMaxSizeBytes() {
        return properties.getMaxSize().toBytes();
    }

    public ValidatedResumeUpload validate(String suppliedFilename, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessException("EMPTY_RESUME_FILE", "The uploaded resume is empty.");
        }
        if (bytes.length > properties.getMaxSize().toBytes()) {
            throw new PayloadTooLargeException("The uploaded resume exceeds the configured size limit.");
        }

        String filename = normalizeFilename(suppliedFilename);
        int dot = filename.lastIndexOf('.');
        if (dot < 1) {
            throw unsupported();
        }
        String extension = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        ResumeFileFormat format = switch (extension) {
            case "pdf" -> ResumeFileFormat.PDF;
            case "docx" -> ResumeFileFormat.DOCX;
            default -> throw unsupported();
        };

        String mediaType = switch (format) {
            case PDF -> {
                if (!hasPdfSignature(bytes)) throw invalidSignature();
                yield "application/pdf";
            }
            case DOCX -> {
                if (!hasDocxContents(bytes)) throw invalidSignature();
                yield "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            }
        };
        return new ValidatedResumeUpload(filename, format, mediaType, bytes);
    }

    public ValidatedResumeUpload validate(String suppliedFilename, InputStream input) {
        if (input == null) {
            throw new BusinessException("EMPTY_RESUME_FILE", "The uploaded resume is empty.");
        }
        long maxBytes = properties.getMaxSize().toBytes();
        try (input) {
            ByteArrayOutputStream bounded = new ByteArrayOutputStream(
                    maxBytes > Integer.MAX_VALUE ? 8192 : (int) maxBytes
            );
            byte[] chunk = new byte[8192];
            long count = 0;
            int read;
            while ((read = input.read(chunk)) != -1) {
                if (read == 0) {
                    throw new PayloadTooLargeException("The uploaded file could not be read completely.");
                }
                count += read;
                if (count > maxBytes) {
                    throw new PayloadTooLargeException("The uploaded resume exceeds the configured size limit.");
                }
                bounded.write(chunk, 0, read);
            }
            if (count == 0) {
                throw new BusinessException("EMPTY_RESUME_FILE", "The uploaded resume is empty.");
            }
            return validate(suppliedFilename, bounded.toByteArray());
        } catch (PayloadTooLargeException | BusinessException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new BusinessException("UPLOAD_READ_FAILED", "The uploaded file could not be read.");
        }
    }

    private static String normalizeFilename(String suppliedFilename) {
        if (suppliedFilename == null || suppliedFilename.isBlank()) {
            throw new BusinessException("INVALID_RESUME_FILENAME", "A valid filename is required.");
        }
        String base = suppliedFilename.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        String normalized = base.replaceAll("[\\p{Cntrl}]", "").trim();
        if (normalized.isEmpty()) {
            throw new BusinessException("INVALID_RESUME_FILENAME", "A valid filename is required.");
        }
        return normalized.length() > 255 ? normalized.substring(normalized.length() - 255) : normalized;
    }

    private static boolean hasPdfSignature(byte[] bytes) {
        if (bytes.length < 5
                || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D'
                || bytes[3] != 'F' || bytes[4] != '-') {
            return false;
        }
        try (PDDocument document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted()) return false;
            int pages = document.getNumberOfPages();
            return pages > 0 && pages <= 100;
        } catch (Exception exception) {
            return false;
        }
    }

    private static boolean hasDocxContents(byte[] bytes) {
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K') return false;
        if (hasEncryptedZipFlags(bytes)) return false;
        long expandedBytes = 0;
        int entries = 0;
        Set<String> entryNames = new HashSet<>();
        byte[] contentTypes = null;
        byte[] document = null;
        byte[] packageRelationships = null;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_DOCX_ENTRIES) return false;
                String name = entry.getName();
                if (name == null || name.isBlank()
                        || name.startsWith("/")
                        || name.contains("../")
                        || name.contains("\\")
                        || !entryNames.add(name)) {
                    return false;
                }
                int method = entry.getMethod();
                if (method != ZipEntry.STORED && method != ZipEntry.DEFLATED) return false;
                if ((entry.getSize() >= 0 && entry.getSize() > MAX_DOCX_ENTRY_BYTES)
                        || hasZip64Extra(entry)) return false;
                ByteArrayOutputStream entryBytes = new ByteArrayOutputStream();
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    expandedBytes += read;
                    if (expandedBytes > MAX_DOCX_EXPANDED_BYTES) return false;
                    if (entryBytes.size() + read > MAX_DOCX_ENTRY_BYTES) return false;
                    entryBytes.write(buffer, 0, read);
                }
                zip.closeEntry();
                switch (name) {
                    case "[Content_Types].xml" -> contentTypes = entryBytes.toByteArray();
                    case "word/document.xml" -> document = entryBytes.toByteArray();
                    case "_rels/.rels" -> packageRelationships = entryBytes.toByteArray();
                    default -> { }
                }
            }
        } catch (IOException exception) {
            return false;
        }
        return contentTypes != null
                && document != null
                && packageRelationships != null
                && validContentTypes(contentTypes)
                && validDocument(document)
                && validPackageRelationships(packageRelationships);
    }

    private static boolean hasZip64Extra(ZipEntry entry) {
        byte[] extra = entry.getExtra();
        if (extra == null) return false;
        for (int index = 0; index + 4 <= extra.length;) {
            int headerId = (extra[index] & 0xff) | ((extra[index + 1] & 0xff) << 8);
            int size = (extra[index + 2] & 0xff) | ((extra[index + 3] & 0xff) << 8);
            if (headerId == 0x0001) return true;
            index += 4 + size;
        }
        return false;
    }

    private static boolean validContentTypes(byte[] bytes) {
        Element root = parseRoot(bytes);
        if (root == null
                || !"Types".equals(root.getLocalName())
                || !OOXML_CONTENT_TYPES_NAMESPACE.equals(root.getNamespaceURI())) {
            return false;
        }
        NodeList overrides = root.getElementsByTagNameNS(
                OOXML_CONTENT_TYPES_NAMESPACE, "Override");
        for (int index = 0; index < overrides.getLength(); index++) {
            Element override = (Element) overrides.item(index);
            if ("/word/document.xml".equals(override.getAttribute("PartName"))
                    && MAIN_DOCUMENT_CONTENT_TYPE.equals(override.getAttribute("ContentType"))) {
                return true;
            }
        }
        return false;
    }

    private static boolean validDocument(byte[] bytes) {
        Element root = parseRoot(bytes);
        if (root == null
                || !"document".equals(root.getLocalName())
                || !OOXML_WORD_NAMESPACE.equals(root.getNamespaceURI())) {
            return false;
        }
        NodeList bodies = root.getElementsByTagNameNS(OOXML_WORD_NAMESPACE, "body");
        return bodies.getLength() == 1;
    }

    private static boolean validPackageRelationships(byte[] bytes) {
        Element root = parseRoot(bytes);
        if (root == null
                || !"Relationships".equals(root.getLocalName())
                || !OOXML_PACKAGE_RELATIONS_NAMESPACE.equals(root.getNamespaceURI())) {
            return false;
        }
        NodeList relationships = root.getElementsByTagNameNS(
                OOXML_PACKAGE_RELATIONS_NAMESPACE, "Relationship");
        for (int index = 0; index < relationships.getLength(); index++) {
            Element relationship = (Element) relationships.item(index);
            if (OFFICE_DOCUMENT_RELATIONSHIP.equals(relationship.getAttribute("Type"))
                    && "word/document.xml".equals(relationship.getAttribute("Target"))
                    && ("".equals(relationship.getAttribute("TargetMode"))
                        || "Internal".equals(relationship.getAttribute("TargetMode")))) {
                return true;
            }
        }
        return false;
    }

    private static Element parseRoot(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            Document document = factory.newDocumentBuilder()
                    .parse(new InputSource(new ByteArrayInputStream(bytes)));
            return document.getDocumentElement();
        } catch (Exception exception) {
            return null;
        }
    }

    private static boolean hasEncryptedZipFlags(byte[] bytes) {
        for (int index = 0; index + 7 < bytes.length; ) {
            int found = indexOfSignature(bytes, index, new byte[]{0x50, 0x4b, 0x03, 0x04});
            if (found < 0) break;
            int flags = (bytes[found + 6] & 0xff) | ((bytes[found + 7] & 0xff) << 8);
            if ((flags & 1) != 0) return true;
            index = found + 30;
        }
        for (int index = 0; index + 9 < bytes.length; ) {
            int found = indexOfSignature(bytes, index, new byte[]{0x50, 0x4b, 0x01, 0x02});
            if (found < 0) break;
            int flags = (bytes[found + 8] & 0xff) | ((bytes[found + 9] & 0xff) << 8);
            if ((flags & 1) != 0) return true;
            index = found + 46;
        }
        return false;
    }

    private static int indexOfSignature(byte[] bytes, int from, byte[] signature) {
        for (int index = from; index + signature.length <= bytes.length; index++) {
            boolean match = true;
            for (int offset = 0; offset < signature.length; offset++) {
                if (bytes[index + offset] != signature[offset]) {
                    match = false;
                    break;
                }
            }
            if (match) return index;
        }
        return -1;
    }

    private static BusinessException unsupported() {
        return new BusinessException("UNSUPPORTED_RESUME_FORMAT", "Only PDF and DOCX resumes are supported.");
    }

    private static BusinessException invalidSignature() {
        return new BusinessException("INVALID_RESUME_CONTENT", "The file contents do not match the supported document format.");
    }

    public record ValidatedResumeUpload(String filename, ResumeFileFormat format,
                                        String mediaType, byte[] bytes) {
    }
}
