package com.developercareeros.api.resume.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.developercareeros.api.resume.domain.DocumentStorageObject;
import com.developercareeros.api.resume.domain.ResumeDocument;
import com.developercareeros.api.resume.domain.ResumeDocumentFile;
import com.developercareeros.api.resume.domain.ResumeExtraction;
import com.developercareeros.api.resume.domain.ResumeExtractionStatus;
import com.developercareeros.api.resume.domain.ResumeFileFormat;
import com.developercareeros.api.resume.domain.ResumeKind;
import com.developercareeros.api.resume.domain.ResumeLifecycleState;
import com.developercareeros.api.resume.domain.ResumeFileRole;
import com.developercareeros.api.resume.domain.StorageObjectState;
import com.developercareeros.api.resume.domain.StoragePurpose;
import com.developercareeros.api.resume.extraction.PdfBoxResumeTextExtractor;
import com.developercareeros.api.resume.extraction.PoiResumeTextExtractor;
import com.developercareeros.api.resume.extraction.ResumeStructuredExtractor;
import com.developercareeros.api.resume.repository.DocumentStorageObjectRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentFileRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentRepository;
import com.developercareeros.api.resume.repository.ResumeExtractionRepository;
import com.developercareeros.api.resume.storage.DocumentStorageService;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResumeExtractionServiceTests {
    @Test
    void startIsIdempotentForAnExistingCompletedExtraction() {
        UUID owner = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();

        ResumeDocumentRepository documents = mock(ResumeDocumentRepository.class);
        ResumeDocumentFileRepository files = mock(ResumeDocumentFileRepository.class);
        DocumentStorageObjectRepository objects =
                mock(DocumentStorageObjectRepository.class);
        ResumeExtractionRepository extractions =
                mock(ResumeExtractionRepository.class);
        DocumentStorageService storage = mock(DocumentStorageService.class);

        ResumeDocument document = mock(ResumeDocument.class);
        when(document.getLifecycleState()).thenReturn(ResumeLifecycleState.STAGED);
        when(documents.findByIdAndUserIdAndKind(documentId, owner, ResumeKind.ORIGINAL))
                .thenReturn(Optional.of(document));

        ResumeDocumentFile file = mock(ResumeDocumentFile.class);
        when(file.getStorageObjectId()).thenReturn(objectId);
        when(files.findByResumeDocumentIdAndUserIdAndKind(
                documentId, owner, ResumeKind.ORIGINAL))
                .thenReturn(Optional.of(file));

        DocumentStorageObject object = mock(DocumentStorageObject.class);
        when(object.getState()).thenReturn(StorageObjectState.AVAILABLE);
        when(object.getSha256()).thenReturn("0".repeat(64));
        when(object.getSizeBytes()).thenReturn(100L);
        when(object.getStorageKey()).thenReturn(UUID.randomUUID().toString());
        when(objects.findForUpdate(
                objectId, owner, StoragePurpose.ORIGINAL_UPLOAD))
                .thenReturn(Optional.of(object));
        when(storage.exists(object.getStorageKey())).thenReturn(true);

        ResumeExtraction extraction = mock(ResumeExtraction.class);
        when(extraction.getStatus()).thenReturn(ResumeExtractionStatus.COMPLETED);
        when(extraction.getSourceSha256()).thenReturn("0".repeat(64));
        when(extraction.getSourceSizeBytes()).thenReturn(100L);
        when(extraction.getResumeDocumentId()).thenReturn(documentId);
        when(extractions.findByResumeDocumentIdAndUserId(documentId, owner))
                .thenReturn(Optional.of(extraction));

        ResumeExtractionService service = new ResumeExtractionService(
                documents,
                files,
                objects,
                extractions,
                storage,
                new PdfBoxResumeTextExtractor(),
                new PoiResumeTextExtractor(),
                new ResumeStructuredExtractor(),
                new ObjectMapper()
        );

        var response = service.start(owner, documentId);

        assertThat(response.resumeDocumentId()).isEqualTo(documentId);
        assertThat(response.status()).isEqualTo("COMPLETED");
        verify(extractions).saveAndFlush(extraction);
    }
}
