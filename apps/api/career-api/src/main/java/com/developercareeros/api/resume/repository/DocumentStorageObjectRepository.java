package com.developercareeros.api.resume.repository;

import com.developercareeros.api.resume.domain.DocumentStorageObject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.developercareeros.api.resume.domain.StorageObjectState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import com.developercareeros.api.resume.domain.StoragePurpose;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentStorageObjectRepository extends JpaRepository<DocumentStorageObject, UUID> {
	Optional<DocumentStorageObject> findByIdAndUserId(UUID id, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select object from DocumentStorageObject object
            where object.id = :id
              and object.userId = :userId
              and object.purpose = :purpose
            """)
    Optional<DocumentStorageObject> findForUpdate(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("purpose") StoragePurpose purpose
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select object from DocumentStorageObject object
            where object.id = :id
            """)
    Optional<DocumentStorageObject> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select object from DocumentStorageObject object
            where object.state in :states
              and object.createdAt < :cutoff
            order by object.createdAt asc, object.id asc
            """)
    List<DocumentStorageObject> findReconciliationCandidates(
            @Param("cutoff") Instant cutoff,
            @Param("states") java.util.Collection<StorageObjectState> states
    );

    List<DocumentStorageObject> findByState(StorageObjectState state);
}
