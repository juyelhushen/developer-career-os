package com.developercareeros.api.application;

import com.developercareeros.api.application.domain.entity.InterviewRound;
import com.developercareeros.api.application.domain.entity.JobApplication;
import com.developercareeros.api.application.domain.enums.ApplicationStatus;
import com.developercareeros.api.application.domain.enums.InterviewStatus;
import com.developercareeros.api.application.domain.enums.InterviewType;
import com.developercareeros.api.application.dto.ApplicationRequest;
import com.developercareeros.api.application.repository.ApplicationStatusHistoryRepository;
import com.developercareeros.api.application.repository.InterviewRoundRepository;
import com.developercareeros.api.application.repository.JobApplicationRepository;
import com.developercareeros.api.application.service.ApplicationService;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
class InterviewApiIntegrationTests {
    private static final UUID USER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final String VALID = """
            {"roundName":"Coding","interviewType":"CODING","status":"SCHEDULED",
             "scheduledAt":"2035-01-01T10:00:00Z","interviewerName":"Alex","notes":"private",
             "feedback":"pending","outcome":"unknown"}
            """;
    @Autowired MockMvc mvc;
    @Autowired ApplicationService service;
    @Autowired InterviewRoundRepository interviews;
    @Autowired JobApplicationRepository applications;
    @Autowired ApplicationStatusHistoryRepository history;
    @Autowired JdbcTemplate jdbc;

    private UUID application(UUID user) {
        return service.create(user, new ApplicationRequest("Acme", "Engineer", null, null, null, null, null,
                null, null, null, null, null, null, null, null)).id();
    }

    private InterviewRound round(UUID parent, String name, InterviewStatus status, Instant time) {
        return interviews.saveAndFlush(new InterviewRound(applications.findById(parent).orElseThrow(), name,
                InterviewType.HR, status, time));
    }

    @Test
    void createsReplacesReschedulesAndDeletesWithoutChangingParentHistory() throws Exception {
        UUID parent = application(USER);
        mvc.perform(get("/api/v1/applications/{id}/interviews", parent).with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(post("/api/v1/applications/{id}/interviews", parent)
                        .with(jwt().jwt(j -> j.subject(USER.toString()))).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.roundName").value("Coding"))
                .andExpect(jsonPath("$.data.applicationId").value(parent.toString()))
                .andExpect(jsonPath("$.data.interviewerName").value("Alex"))
                .andExpect(jsonPath("$.data.feedback").value("pending"))
                .andExpect(jsonPath("$.data.version").value(0));
        UUID id = interviews.findOwnedOrdered(parent, USER).getFirst().getId();
        String path = "/api/v1/applications/" + parent + "/interviews/" + id;
        String replacement = """
                {"roundName":"Final","interviewType":"MANAGERIAL","status":"SCHEDULED",
                 "scheduledAt":"2036-02-02T10:00:00Z","expectedVersion":0}
                """;
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(replacement))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.scheduledAt").value("2036-02-02T10:00:00Z"))
                .andExpect(jsonPath("$.data.interviewerName").isEmpty())
                .andExpect(jsonPath("$.data.notes").isEmpty()).andExpect(jsonPath("$.data.version").value(1));
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(replacement.replace("Final", "Stale")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        assertThat(interviews.findById(id).orElseThrow().getRoundName()).isEqualTo("Final");
        mvc.perform(delete(path).with(jwt().jwt(j -> j.subject(USER.toString())))).andExpect(status().isNoContent())
                .andExpect(content().string(""));
        assertThat(interviews.findById(id)).isEmpty();
        assertThat(applications.findById(parent).orElseThrow().getApplicationStatus()).isEqualTo(ApplicationStatus.SAVED);
        assertThat(history.findByApplicationIdAndApplicationUserIdOrderByChangedAtAscIdAsc(parent, USER)).hasSize(1);
    }

    @Test
    void validatesFieldsEnumsScheduleAndUpdateVersion() throws Exception {
        UUID parent = application(USER);
        String path = "/api/v1/applications/" + parent + "/interviews";
        String[] invalid = {"{}", "{\"roundName\":\" \",\"interviewType\":\"HR\",\"status\":\"COMPLETED\"}",
                "{\"roundName\":\"" + "x".repeat(151) + "\",\"interviewType\":\"HR\",\"status\":\"COMPLETED\"}",
                "{\"roundName\":\"HR\",\"interviewType\":\"NOPE\",\"status\":\"COMPLETED\"}",
                "{\"roundName\":\"HR\",\"interviewType\":1,\"status\":\"COMPLETED\"}",
                "{\"roundName\":\"HR\",\"interviewType\":\"HR\",\"status\":\"RESCHEDULED\"}",
                "{\"roundName\":\"HR\",\"interviewType\":\"HR\",\"status\":\"SCHEDULED\"}",
                "{\"roundName\":\"HR\",\"interviewType\":\"HR\",\"status\":\"COMPLETED\",\"notes\":\"" + "x".repeat(10001) + "\"}"};
        for (String body : invalid) {
            mvc.perform(post(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        var existing = round(parent, "HR", InterviewStatus.COMPLETED, null);
        mvc.perform(put(path + "/" + existing.getId()).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isBadRequest());
        mvc.perform(put(path + "/" + existing.getId()).with(jwt().jwt(j -> j.subject(USER.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roundName\":\"HR\",\"interviewType\":\"HR\",\"status\":\"SCHEDULED\",\"expectedVersion\":0}"))
                .andExpect(status().isBadRequest());
        assertThat(interviews.findById(existing.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.COMPLETED);
    }

    @Test
    void acceptsAllInterviewTypesAndUnscheduledCompletedOrCancelledRounds() throws Exception {
        UUID parent = application(USER);
        for (InterviewType type : InterviewType.values()) {
            mvc.perform(post("/api/v1/applications/{id}/interviews", parent)
                            .with(jwt().jwt(j -> j.subject(USER.toString()))).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"roundName\":\"Interview\",\"interviewType\":\"" + type
                                    + "\",\"status\":\"COMPLETED\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.data.interviewType").value(type.name()));
        }
        mvc.perform(post("/api/v1/applications/{id}/interviews", parent)
                        .with(jwt().jwt(j -> j.subject(USER.toString()))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roundName\":\"Cancelled\",\"interviewType\":\"OTHER\",\"status\":\"CANCELLED\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.scheduledAt").isEmpty());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void updateVersionAndStaleConflictHoldAcrossCommittedTransactions() throws Exception {
        UUID user = UUID.randomUUID();
        UUID parent = application(user);
        mvc.perform(post("/api/v1/applications/{id}/interviews", parent)
                        .with(jwt().jwt(j -> j.subject(user.toString()))).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated());
        UUID id = interviews.findOwnedOrdered(parent, user).getFirst().getId();
        String path = "/api/v1/applications/" + parent + "/interviews/" + id;
        String update = "{\"roundName\":\"Final\",\"interviewType\":\"HR\",\"status\":\"COMPLETED\",\"expectedVersion\":0}";
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(user.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        mvc.perform(put(path).with(jwt().jwt(j -> j.subject(user.toString())))
                        .contentType(MediaType.APPLICATION_JSON).content(update.replace("Final", "Stale")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        assertThat(interviews.findById(id).orElseThrow().getRoundName()).isEqualTo("Final");
    }

    @Test
    void foreignAndWrongParentCombinationsReturnNotFound() throws Exception {
        UUID parent = application(USER);
        UUID sibling = application(USER);
        UUID foreign = application(OTHER);
        UUID id = round(parent, "HR", InterviewStatus.COMPLETED, null).getId();
        for (UUID badParent : new UUID[]{foreign, UUID.randomUUID()}) {
            mvc.perform(get("/api/v1/applications/{id}/interviews", badParent)
                    .with(jwt().jwt(j -> j.subject(USER.toString())))).andExpect(status().isNotFound());
            mvc.perform(post("/api/v1/applications/{id}/interviews", badParent)
                            .with(jwt().jwt(j -> j.subject(USER.toString()))).contentType(MediaType.APPLICATION_JSON).content(VALID))
                    .andExpect(status().isNotFound());
        }
        for (String path : new String[]{"/api/v1/applications/" + sibling + "/interviews/" + id,
                "/api/v1/applications/" + foreign + "/interviews/" + id,
                "/api/v1/applications/" + parent + "/interviews/" + UUID.randomUUID()}) {
            mvc.perform(put(path).with(jwt().jwt(j -> j.subject(USER.toString())))
                            .contentType(MediaType.APPLICATION_JSON).content(VALID.replaceFirst("\\{", "{\"expectedVersion\":0,")))
                    .andExpect(status().isNotFound());
            mvc.perform(delete(path).with(jwt().jwt(j -> j.subject(USER.toString())))).andExpect(status().isNotFound());
        }
        mvc.perform(delete("/api/v1/applications/{parent}/interviews/{id}", parent, id)
                .with(jwt().jwt(j -> j.subject(OTHER.toString())))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/applications/upcoming-interviews")).andExpect(status().isUnauthorized());
        assertThat(interviews.findById(id)).isPresent();
    }

    @Test
    void listsChronologicallyWithDeterministicTiesAndNullLast() throws Exception {
        UUID parent = application(USER);
        Instant time = Instant.parse("2035-01-01T00:00:00Z");
        round(parent, "Unscheduled", InterviewStatus.COMPLETED, null);
        var first = round(parent, "One", InterviewStatus.SCHEDULED, time);
        var second = round(parent, "Two", InterviewStatus.SCHEDULED, time);
        UUID expected = jdbc.queryForObject("select id from interview_rounds where application_id = ? and scheduled_at is not null order by scheduled_at, id limit 1", UUID.class, parent);
        assertThat(expected).isIn(first.getId(), second.getId());
        mvc.perform(get("/api/v1/applications/{id}/interviews", parent).with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].id").value(expected.toString()))
                .andExpect(jsonPath("$.data[2].roundName").value("Unscheduled"));
    }

    @Test
    void upcomingFiltersOwnerStatusTimeAndArchiveAndPaginatesTies() throws Exception {
        UUID parent = application(USER);
        UUID archived = application(USER);
        UUID foreign = application(OTHER);
        Instant future = Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        round(parent, "First", InterviewStatus.SCHEDULED, future);
        round(parent, "Second", InterviewStatus.SCHEDULED, future);
        round(parent, "Past", InterviewStatus.SCHEDULED, Instant.now().minus(1, ChronoUnit.DAYS));
        round(parent, "Done", InterviewStatus.COMPLETED, future);
        round(parent, "Cancelled", InterviewStatus.CANCELLED, future);
        round(archived, "Archived", InterviewStatus.SCHEDULED, future);
        round(foreign, "Foreign", InterviewStatus.SCHEDULED, future);
        service.archive(USER, archived, true);
        UUID firstId = jdbc.queryForObject("select id from interview_rounds where application_id = ? and status = 'SCHEDULED' and scheduled_at = ? order by id limit 1",
                UUID.class, parent, java.sql.Timestamp.from(future));
        mvc.perform(get("/api/v1/applications/upcoming-interviews?size=1")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.items[0].interview.id").value(firstId.toString()))
                .andExpect(jsonPath("$.data.items[0].companyName").value("Acme"))
                .andExpect(jsonPath("$.data.items[0].jobTitle").value("Engineer"));
        mvc.perform(get("/api/v1/applications/upcoming-interviews?page=1&size=1")
                        .with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].interview.id").value(org.hamcrest.Matchers.not(firstId.toString())));
        mvc.perform(get("/api/v1/applications/upcoming-interviews").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.size").value(20));
        mvc.perform(get("/api/v1/applications/upcoming-interviews?size=100").with(jwt().jwt(j -> j.subject(USER.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.size").value(100));
        for (String query : new String[]{"size=0", "size=101", "page=-1", "page=x", "sort=id,asc", "size=1&size=2"}) {
            mvc.perform(get("/api/v1/applications/upcoming-interviews?" + query)
                    .with(jwt().jwt(j -> j.subject(USER.toString())))).andExpect(status().isBadRequest());
        }
    }
}
