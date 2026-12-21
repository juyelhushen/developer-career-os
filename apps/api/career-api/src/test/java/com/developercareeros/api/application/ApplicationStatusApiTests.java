package com.developercareeros.api.application;

import com.developercareeros.api.application.domain.entity.ApplicationStatusHistory;
import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.application.service.ApplicationService;
import com.developercareeros.api.identity.IdentityTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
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
class ApplicationStatusApiTests {
    private static final UUID USER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("20000000-0000-0000-0000-000000000001");
    @Autowired MockMvc mvc;
    @Autowired ApplicationService service;
    @Autowired JobApplicationRepository applications;
    @Autowired ApplicationStatusHistoryRepository history;

    private UUID create() {
        return service.create(USER, new ApplicationRequest("Acme", "Engineer", null, null, null, null, null,
                null, null, null, null, null, LocalDate.of(2024, 1, 1), null, null)).id();
    }

    @Test
    void allStatusesIncludingBackwardTransitionsAppendExactlyOneEntryAndPreserveInitialAndAppliedDate() throws Exception {
        UUID id = create();
        var initial = history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(id, USER).getFirst();
        UUID initialId = initial.getId();
        long version = 0;
        ApplicationStatus previous = ApplicationStatus.SAVED;
        ApplicationStatus[] transitions = {ApplicationStatus.APPLIED, ApplicationStatus.ASSESSMENT,
                ApplicationStatus.INTERVIEW, ApplicationStatus.OFFER, ApplicationStatus.REJECTED,
                ApplicationStatus.WITHDRAWN, ApplicationStatus.SAVED};
        for (ApplicationStatus next : transitions) {
            mvc.perform(post("/api/v1/applications/{id}/status", id).with(jwt().jwt(j -> j.subject(USER.toString())))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"" + next + "\",\"expectedVersion\":" + version + ",\"note\":\"note\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.applicationStatus").value(next.name()))
                    .andExpect(jsonPath("$.data.version").value(++version))
                    .andExpect(jsonPath("$.data.appliedDate").value("2024-01-01"));
            var entries = history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(id, USER);
            assertThat(entries).hasSize((int) version + 1);
            var last = entries.getLast();
            assertThat(last.getPreviousStatus()).isEqualTo(previous);
            assertThat(last.getNewStatus()).isEqualTo(next);
            assertThat(last.getNote()).isEqualTo("note");
            previous = next;
        }
        var first = history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(id, USER).getFirst();
        assertThat(first.getId()).isEqualTo(initialId);
        assertThat(first.getPreviousStatus()).isNull();
        assertThat(first.getNewStatus()).isEqualTo(ApplicationStatus.SAVED);
    }

    @Test
    void rejectsInvalidSameAndStaleRequestsWithoutWritingHistory() throws Exception {
        UUID id = create();
        String path = "/api/v1/applications/" + id + "/status";
        String[] invalid = {"{}", "{\"status\":\"INVALID\",\"expectedVersion\":0}", "{\"status\":1,\"expectedVersion\":0}",
                "{\"status\":\"APPLIED\"}", "{\"status\":\"APPLIED\",\"expectedVersion\":-1}",
                "{\"status\":\"APPLIED\",\"expectedVersion\":0,\"note\":\"" + "x".repeat(2001) + "\"}"};
        for (String body : invalid) {
            mvc.perform(post(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SAVED\",\"expectedVersion\":0}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SAME_APPLICATION_STATUS"));
        mvc.perform(post(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"APPLIED\",\"expectedVersion\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        assertThat(applications.findById(id).orElseThrow().getApplicationStatus()).isEqualTo(ApplicationStatus.SAVED);
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(id, USER)).hasSize(1);
    }

    @Test
    void historyHasDeterministicOrderAndOnlyPublicFields() throws Exception {
        UUID id = create();
        JobApplication application = applications.findById(id).orElseThrow();
        Instant same = Instant.parse("2030-01-01T00:00:00Z");
        var a = history.save(new ApplicationStatusHistory(application, ApplicationStatus.SAVED, ApplicationStatus.APPLIED, same, "a"));
        var b = history.save(new ApplicationStatusHistory(application, ApplicationStatus.APPLIED, ApplicationStatus.OFFER, same, "b"));
        String firstNote = history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(id, USER).get(1).getNote();
        assertThat(firstNote).isIn(a.getNote(), b.getNote());
        mvc.perform(get("/api/v1/applications/{id}/status-history", id).with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].previousStatus").isEmpty())
                .andExpect(jsonPath("$.data[0].newStatus").value("SAVED"))
                .andExpect(jsonPath("$.data[0].changedAt").exists())
                .andExpect(jsonPath("$.data[0].id").doesNotExist())
                .andExpect(jsonPath("$.data[0].application").doesNotExist())
                .andExpect(jsonPath("$.data[1].note").value(firstNote))
                .andExpect(jsonPath("$.data[1].changedAt").value("2030-01-01T00:00:00Z"));
    }

    @Test
    void foreignAndMissingResourcesAreConcealedAndPutCannotModifyHistory() throws Exception {
        UUID id = create();
        for (UUID target : new UUID[]{id, UUID.randomUUID()}) {
            mvc.perform(get("/api/v1/applications/{id}/status-history", target)
                    .with(jwt().jwt(j -> j.subject(OTHER.toString())))).andExpect(status().isNotFound());
            mvc.perform(post("/api/v1/applications/{id}/status", target)
                            .with(jwt().jwt(j -> j.subject(OTHER.toString())))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"APPLIED\",\"expectedVersion\":0}"))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(put("/api/v1/applications/{id}", id).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Changed\",\"jobTitle\":\"Engineer\",\"expectedVersion\":0,"
                                + "\"applicationStatus\":\"OFFER\",\"statusHistory\":[]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.applicationStatus").value("SAVED"));
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(id, USER)).hasSize(1);
        mvc.perform(get("/api/v1/applications/{id}/status-history", id)).andExpect(status().isUnauthorized());
    }
}
