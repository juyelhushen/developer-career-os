package com.developercareeros.api.resume.service;

import com.developercareeros.api.common.exception.ResourceNotFoundException;
import com.developercareeros.api.identity.repository.IdentityUserRepository;
import com.developercareeros.api.resume.domain.DocumentStorageObject;
import com.developercareeros.api.resume.domain.StoragePurpose;
import com.developercareeros.api.resume.repository.CurrentResumeSlotRepository;
import com.developercareeros.api.resume.repository.DocumentStorageObjectRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentArtifactSetRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentFileRepository;
import com.developercareeros.api.resume.repository.ResumeDocumentRepository;
import com.developercareeros.api.resume.storage.DocumentStorageService;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ResumeStorageLifecycleTests {
    @Test
    void rejectsAssociationForDeletePendingObject() {
        UUID owner = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        DocumentStorageObjectRepository objects =
                mock(DocumentStorageObjectRepository.class);
        DocumentStorageObject pending = mock(DocumentStorageObject.class);
        when(pending.canAssociate()).thenReturn(false);
        when(objects.findForUpdate(objectId, owner, StoragePurpose.ORIGINAL_UPLOAD))
                .thenReturn(Optional.of(pending));
        ResumeManagementService service = service(objects);

        assertThatThrownBy(() -> service.associateAndVerifyStorageObject(
                owner, objectId, StoragePurpose.ORIGINAL_UPLOAD))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsAssociationForDeletedObject() {
        UUID owner = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        DocumentStorageObjectRepository objects =
                mock(DocumentStorageObjectRepository.class);
        DocumentStorageObject deleted = mock(DocumentStorageObject.class);
        when(deleted.canAssociate()).thenReturn(false);
        when(objects.findForUpdate(objectId, owner, StoragePurpose.ORIGINAL_UPLOAD))
                .thenReturn(Optional.of(deleted));

        ResumeManagementService service = service(objects);
        assertThatThrownBy(() -> service.associateAndVerifyStorageObject(
                owner, objectId, StoragePurpose.ORIGINAL_UPLOAD))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private static ResumeManagementService service(
            DocumentStorageObjectRepository objects
    ) {
        return new ResumeManagementService(
                mock(IdentityUserRepository.class),
                mock(ResumeDocumentRepository.class),
                mock(ResumeDocumentFileRepository.class),
                mock(ResumeDocumentArtifactSetRepository.class),
                mock(CurrentResumeSlotRepository.class),
                objects,
                mock(DocumentStorageService.class),
                mock(ResumeUploadValidator.class)
        );
    }
}
