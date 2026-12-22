package com.developercareeros.api.resume;

import com.developercareeros.api.identity.IdentityTestConfiguration;
import com.developercareeros.api.resume.domain.ResumeVersionOrigin;
import com.developercareeros.api.resume.domain.ResumeVersionStatus;
import com.developercareeros.api.resume.repository.ResumeRepository;
import com.developercareeros.api.resume.repository.ResumeVersionRepository;
import com.developercareeros.api.resume.service.ResumeVersionAllocator;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@Import(IdentityTestConfiguration.class)
@Transactional
class ResumeApiIntegrationTests {
    private static final UUID USER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("20000000-0000-0000-0000-000000000001");
    @Autowired MockMvc mvc;
    @Autowired ResumeRepository resumes;
    @Autowired ResumeVersionRepository versions;
    @Autowired ResumeVersionAllocator allocator;
    @Autowired EntityManagerFactory entityManagerFactory;
    @Autowired JdbcTemplate jdbc;

    private UUID create(UUID owner, String title) {
        return resumes.saveAndFlush(new com.developercareeros.api.resume.domain.Resume(owner, title)).getId();
    }

    private UUID add(UUID resumeId, ResumeVersionStatus status) {
        return allocator.allocate(USER, resumeId, ResumeVersionOrigin.UPLOAD, "resume.pdf", "private-key",
                "application/pdf", 100, "a".repeat(64), status);
    }

    @Test
    void hibernateValidatesTheH2GeneratedMappings() {
        entityManagerFactory.unwrap(SessionFactory.class).getSchemaManager().validateMappedObjects();
    }

    @Test
    void uniqueVersionNumberIsEnforcedByTheDatabase() {
        UUID id = create(USER, "Resume");
        add(id, ResumeVersionStatus.READY);
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            var savepoint = connection.setSavepoint();
            try (var statement = connection.prepareStatement(
                    "insert into resume_versions (id, resume_id, version_number, origin, status, created_at) values (?, ?, 1, 'UPLOAD', 'PROCESSING', current_timestamp)")) {
                statement.setObject(1, UUID.randomUUID());
                statement.setObject(2, id);
                org.assertj.core.api.Assertions.assertThatThrownBy(statement::executeUpdate)
                        .isInstanceOf(java.sql.SQLException.class);
            } finally {
                connection.rollback(savepoint);
            }
            return null;
        });
    }

    @Test
    void createsUsingJwtWithoutPlaceholderOrUserExposure() throws Exception {
        mvc.perform(post("/api/v1/resumes").with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\" Backend \",\"userId\":\"" + OTHER + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.title").value("Backend"))
                .andExpect(jsonPath("$.data.userId").doesNotExist())
                .andExpect(jsonPath("$.data.activeVersionId").isEmpty());
        var saved = resumes.findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(USER,
                org.springframework.data.domain.PageRequest.of(0, 20)).getContent().getFirst();
        assertThat(versions.findByResumeIdAndResumeUserIdOrderByVersionNumberAsc(saved.getId(), USER)).isEmpty();
        assertThat(resumes.findByIdAndUserId(saved.getId(), OTHER)).isEmpty();
        mvc.perform(get("/api/v1/resumes/" + saved.getId()).with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.versions").isEmpty());
        mvc.perform(post("/api/v1/resumes").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"X\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validatesTitleAndPaginationAndScopesListingAndDetail() throws Exception {
        UUID own = create(USER, "One");
        create(USER, "Two");
        UUID foreign = create(OTHER, "Private");
        for (String invalid : new String[]{"{}", "{\"title\":\" \"}", "{\"title\":\"" + "x".repeat(151) + "\"}"}) {
            mvc.perform(post("/api/v1/resumes").with(jwt().jwt(j -> j.subject(USER.toString())))
                    .contentType(MediaType.APPLICATION_JSON).content(invalid)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/resumes?size=1").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2));
        for (String query : new String[]{"size=0", "size=101", "page=-1", "unknown=1", "page=1&page=2",
                "archived=", "archived=yes", "archived=TRUE", "archived=true&archived=false"}) {
            mvc.perform(get("/api/v1/resumes?" + query).with(jwt().jwt(j -> j.subject(USER.toString()))))
                    .andExpect(status().isBadRequest());
        }
        for (UUID id : new UUID[]{foreign, UUID.randomUUID()}) {
            mvc.perform(get("/api/v1/resumes/" + id).with(jwt().jwt(j -> j.subject(USER.toString()))))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/v1/resumes/" + id + "/archive").with(jwt().jwt(j -> j.subject(USER.toString()))))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/v1/resumes/" + own).with(jwt().jwt(j -> j.subject(OTHER.toString()))))
                .andExpect(status().isNotFound());
    }

    @Test
    void filtersArchivedResumesByOwnerWithStablePagination() throws Exception {
        UUID first = create(USER, "First");
        UUID second = create(USER, "Second");
        UUID foreign = create(OTHER, "Foreign");
        create(USER, "Active");
        for (UUID id : new UUID[]{first, second}) {
            mvc.perform(post("/api/v1/resumes/" + id + "/archive")
                    .with(jwt().jwt(j -> j.subject(USER.toString())))).andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/resumes/" + foreign + "/archive")
                .with(jwt().jwt(j -> j.subject(OTHER.toString())))).andExpect(status().isOk());
        jdbc.update("update resumes set updated_at = timestamp '2026-01-01 00:00:00' where id = ?", first);
        jdbc.update("update resumes set updated_at = timestamp '2026-01-02 00:00:00' where id = ?", second);
        mvc.perform(get("/api/v1/resumes?archived=true&size=1&page=0")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(second.toString()));
        mvc.perform(get("/api/v1/resumes?archived=true&size=1&page=1")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(first.toString()));
        mvc.perform(get("/api/v1/resumes?archived=false").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("Active"));
        mvc.perform(get("/api/v1/resumes?archived=true").with(jwt().jwt(j -> j.subject(OTHER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(foreign.toString()));
        mvc.perform(post("/api/v1/resumes/" + foreign + "/restore")
                .with(jwt().jwt(j -> j.subject(USER.toString())))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/resumes?archived=true")).andExpect(status().isUnauthorized());
    }

    @Test
    void optimisticUpdateAndArchiveRestore() throws Exception {
        UUID id = create(USER, "Original");
        String path = "/api/v1/resumes/" + id;
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString()))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated\",\"expectedVersion\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString()))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Stale\",\"expectedVersion\":0}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString()))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No version\"}")).andExpect(status().isBadRequest());
        for (int i = 0; i < 2; i++) mvc.perform(post(path + "/archive").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.archivedAt").isNotEmpty());
        mvc.perform(get("/api/v1/resumes?archived=true").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(jsonPath("$.data.totalElements").value(1));
        mvc.perform(get("/api/v1/resumes").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        for (int i = 0; i < 2; i++) mvc.perform(post(path + "/restore").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.archivedAt").isEmpty());
        mvc.perform(get("/api/v1/resumes?archived=true").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        assertThat(resumes.findByIdAndUserId(id, USER).orElseThrow().getTitle()).isEqualTo("Updated");
    }

    @Test
    void selectsOnlyOwnedReadyVersionsAndRejectsStaleAndArchivedChanges() throws Exception {
        UUID id = create(USER, "Resume");
        UUID other = create(USER, "Other");
        UUID ready = add(id, ResumeVersionStatus.READY);
        UUID otherReady = add(other, ResumeVersionStatus.READY);
        String path = "/api/v1/resumes/" + id;
        for (ResumeVersionStatus status : new ResumeVersionStatus[]{ResumeVersionStatus.PROCESSING,
                ResumeVersionStatus.FAILED, ResumeVersionStatus.REJECTED}) {
            UUID version = add(id, status);
            mvc.perform(post(path + "/active-version").with(jwt().jwt(j -> j.subject(USER.toString())))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"versionId\":\"" + version + "\",\"expectedVersion\":0}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RESUME_VERSION_NOT_READY"));
        }
        mvc.perform(post(path + "/active-version").with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionId\":\"" + otherReady + "\",\"expectedVersion\":0}"))
                .andExpect(status().isNotFound());
        mvc.perform(post(path + "/active-version").with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionId\":\"" + otherReady + "\",\"expectedVersion\":9}"))
                .andExpect(status().isNotFound());
        mvc.perform(post(path + "/active-version").with(jwt().jwt(j -> j.subject(OTHER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionId\":\"" + ready + "\",\"expectedVersion\":0}"))
                .andExpect(status().isNotFound());
        mvc.perform(post(path + "/active-version").with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionId\":\"" + ready + "\",\"expectedVersion\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.activeVersionId").value(ready.toString()))
                .andExpect(jsonPath("$.data.version").value(1));
        mvc.perform(get(path).with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(jsonPath("$.data.versions.length()").value(4))
                .andExpect(jsonPath("$.data.versions[0].storageKey").doesNotExist());
        mvc.perform(post(path + "/active-version").with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionId\":\"" + ready + "\",\"expectedVersion\":0}"))
                .andExpect(status().isConflict());
        mvc.perform(post(path + "/archive").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk());
        long latest = resumes.findByIdAndUserId(id, USER).orElseThrow().getVersion();
        mvc.perform(post(path + "/active-version").with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"versionId\":\"" + ready + "\",\"expectedVersion\":" + latest + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RESUME_ARCHIVED"));
        assertThat(versions.findByResumeIdAndResumeUserIdOrderByVersionNumberAsc(id, USER)).hasSize(4);
    }
}
