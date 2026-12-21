package com.developercareeros.api.application;

import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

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
class ApplicationApiIntegrationTests {
    private static final UUID USER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final String VALID = """
            {"companyName":"Acme","jobTitle":"Engineer","jobUrl":"https://example.com/job",
             "minimumSalary":10.00,"maximumSalary":20.00}
            """;
    @Autowired MockMvc mvc;
    @Autowired JobApplicationRepository applications;
    @Autowired ApplicationStatusHistoryRepository history;
    @Autowired JdbcTemplate jdbc;

    @Test
    void createUsesJwtAndWritesInitialHistory() throws Exception {
        mvc.perform(post("/api/v1/applications").with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":"20000000-0000-0000-0000-000000000001",
                                 "companyName":"Acme","jobTitle":"Engineer"}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.applicationStatus").value("SAVED"))
                .andExpect(jsonPath("$.data.currency").value("INR")).andExpect(jsonPath("$.data.userId").doesNotExist());
        var saved = applications.findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(USER,
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent().getFirst();
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(saved.getId(), USER))
                .singleElement().satisfies(entry -> {
                    assertThat(entry.getPreviousStatus()).isNull();
                    assertThat(entry.getNewStatus()).isEqualTo(ApplicationStatus.SAVED);
                });
    }

    @Test
    void validatesRequiredValuesSalaryUrlsAndVersion() throws Exception {
        String[] invalid = {
                "{}", "{\"companyName\":\" \",\"jobTitle\":\"Engineer\"}",
                "{\"companyName\":\"" + "x".repeat(151) + "\",\"jobTitle\":\"Engineer\"}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"minimumSalary\":2,\"maximumSalary\":1}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"minimumSalary\":-1}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"minimumSalary\":1.001}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"currency\":\"inr\"}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"jobUrl\":\"ftp://example.com\"}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"jobUrl\":\"https://user:pass@example.com\"}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"jobUrl\":\"https://example.com:65536\"}",
                "{\"companyName\":\"A\",\"jobTitle\":\"B\",\"jobUrl\":\"https:///path\"}"
        };
        for (String body : invalid) {
            mvc.perform(post("/api/v1/applications").with(jwt().jwt(j -> j.subject(USER.toString())))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(put("/api/v1/applications/" + UUID.randomUUID())
                        .with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isBadRequest());
    }

    @Test
    void scopedFilteringPaginationSortingAndInvalidParameters() throws Exception {
        JobApplication one = applications.saveAndFlush(new JobApplication(USER, "Acme", "Java Engineer"));
        JobApplication two = applications.saveAndFlush(new JobApplication(USER, "Beta", "Java Developer"));
        two.setApplicationStatus(ApplicationStatus.APPLIED);
        applications.saveAndFlush(new JobApplication(OTHER, "Acme", "Java Engineer"));
        applications.flush();
        mvc.perform(get("/api/v1/applications").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(two.getId().toString()));
        mvc.perform(get("/api/v1/applications?size=1&sort=companyName,asc")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(one.getId().toString()));
        mvc.perform(get("/api/v1/applications?size=100&sort=jobTitle,desc")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.size").value(100));
        mvc.perform(get("/api/v1/applications?status=APPLIED&company=et&title=developer")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(two.getId().toString()));
        mvc.perform(get("/api/v1/applications?company=%25")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
        String[] invalid = {"page=-1", "page=abc", "size=0", "size=101", "sort=userId,asc",
                "sort=companyName", "sort=updatedAt,sideways", "status=INVALID", "company=", "unknown=x", "size=1&size=2"};
        for (String query : invalid) {
            mvc.perform(get("/api/v1/applications?" + query).with(jwt().jwt(j -> j.subject(USER.toString()))))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void defaultOrderUsesIdAsTieBreakerAndPaginatesInDatabase() throws Exception {
        JobApplication one = applications.saveAndFlush(new JobApplication(USER, "First", "Role"));
        JobApplication two = applications.saveAndFlush(new JobApplication(USER, "Second", "Role"));
        jdbc.update("update job_applications set updated_at = ? where user_id = ?",
                java.sql.Timestamp.valueOf("2025-01-01 00:00:00"), USER);
        UUID expected = jdbc.queryForObject(
                "select id from job_applications where user_id = ? order by updated_at desc, id desc limit 1", UUID.class, USER);
        assertThat(expected).isIn(one.getId(), two.getId());
        mvc.perform(get("/api/v1/applications?size=1").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(expected.toString()));
    }

    @Test
    void updatesPreserveStatusAndRejectStaleAndForeignAccess() throws Exception {
        JobApplication entity = applications.saveAndFlush(new JobApplication(USER, "Original", "Role"));
        entity.setApplicationStatus(ApplicationStatus.INTERVIEW);
        applications.flush();
        long version = entity.getVersion();
        String update = "{\"companyName\":\"Changed\",\"jobTitle\":\"New\",\"expectedVersion\":" + version + "}";
        String path = "/api/v1/applications/" + entity.getId();
        mvc.perform(get(path).with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.companyName").value("Original"));
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.applicationStatus").value("INTERVIEW"))
                .andExpect(jsonPath("$.data.version").value(version + 1));
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(update.replace("Changed", "Stale")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        assertThat(applications.findById(entity.getId()).orElseThrow().getCompanyName()).isEqualTo("Changed");
        for (String target : new String[]{path, "/api/v1/applications/" + UUID.randomUUID()}) {
            mvc.perform(get(target).with(jwt().jwt(j -> j.subject(OTHER.toString())))).andExpect(status().isNotFound());
            mvc.perform(put(target).with(jwt().jwt(j -> j.subject(OTHER.toString())))
                            .contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isNotFound());
            mvc.perform(post(target + "/archive").with(jwt().jwt(j -> j.subject(OTHER.toString())))).andExpect(status().isNotFound());
            mvc.perform(post(target + "/restore").with(jwt().jwt(j -> j.subject(OTHER.toString())))).andExpect(status().isNotFound());
        }
    }

    @Test
    void archiveAndRestoreAreIdempotentAndAffectListing() throws Exception {
        JobApplication entity = applications.saveAndFlush(new JobApplication(USER, "Company", "Role"));
        String path = "/api/v1/applications/" + entity.getId();
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(path + "/archive").with(jwt().jwt(j -> j.subject(USER.toString()))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.archivedAt").isNotEmpty());
        }
        mvc.perform(get("/api/v1/applications").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(path + "/restore").with(jwt().jwt(j -> j.subject(USER.toString()))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.archivedAt").isEmpty());
        }
        mvc.perform(get("/api/v1/applications").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(jsonPath("$.data.totalElements").value(1));
        mvc.perform(get("/api/v1/applications")).andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void createAndUpdateCommitWithVersionChecks() throws Exception {
        UUID user = UUID.randomUUID();
        mvc.perform(post("/api/v1/applications").with(jwt().jwt(j -> j.subject(user.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated());
        var saved = applications.findByUserIdAndArchivedAtIsNullOrderByUpdatedAtDescIdDesc(user,
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent().getFirst();
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(saved.getId(), user)).hasSize(1);
        mvc.perform(put("/api/v1/applications/" + saved.getId()).with(jwt().jwt(j -> j.subject(user.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Changed\",\"jobTitle\":\"Engineer\",\"expectedVersion\":" + saved.getVersion() + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(saved.getVersion() + 1));
        assertThat(applications.findById(saved.getId()).orElseThrow().getCompanyName()).isEqualTo("Changed");
    }
}
