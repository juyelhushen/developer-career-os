package com.developercareeros.api.resume.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ResumeDocumentArtifactSetTests {
    @Test
    void originalArtifactSetMapsOriginalFileOnly() {
        UUID owner = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        UUID originalFileId = UUID.randomUUID();

        ResumeDocumentArtifactSet set =
                new ResumeDocumentArtifactSet(
                        owner, documentId, originalFileId, ResumeFileFormat.PDF);

        assertThat(set.getKind()).isEqualTo(ResumeKind.ORIGINAL);
        assertThat(set.getOriginalFileId()).isEqualTo(originalFileId);
        assertThat(set.getOriginalFormat()).isEqualTo(ResumeFileFormat.PDF);
        assertThat(set.getPdfFileId()).isNull();
        assertThat(set.getPdfFormat()).isEqualTo(ResumeFileFormat.PDF);
        assertThat(set.getDocxFileId()).isNull();
        assertThat(set.getDocxFormat()).isEqualTo(ResumeFileFormat.DOCX);
        assertThat(set.getCreatedAt()).isNotNull();
    }

    @Test
    void updatedArtifactSetMapsPdfAndDocxFiles() {
        UUID owner = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        UUID pdfFileId = UUID.randomUUID();
        UUID docxFileId = UUID.randomUUID();

        ResumeDocumentArtifactSet set =
                new ResumeDocumentArtifactSet(
                        owner, documentId, pdfFileId, docxFileId);

        assertThat(set.getKind()).isEqualTo(ResumeKind.UPDATED);
        assertThat(set.getOriginalFileId()).isNull();
        assertThat(set.getPdfFileId()).isEqualTo(pdfFileId);
        assertThat(set.getPdfFormat()).isEqualTo(ResumeFileFormat.PDF);
        assertThat(set.getDocxFileId()).isEqualTo(docxFileId);
        assertThat(set.getDocxFormat()).isEqualTo(ResumeFileFormat.DOCX);
        assertThat(set.getCreatedAt()).isNotNull();
    }
}
