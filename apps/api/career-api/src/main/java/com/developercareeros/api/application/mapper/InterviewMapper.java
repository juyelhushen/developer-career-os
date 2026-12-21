package com.developercareeros.api.application.mapper;

import com.developercareeros.api.application.domain.entity.InterviewRound;
import com.developercareeros.api.application.domain.enums.InterviewStatus;
import com.developercareeros.api.application.domain.enums.InterviewType;
import com.developercareeros.api.application.dto.InterviewRequest;
import com.developercareeros.api.application.dto.InterviewResponse;
import com.developercareeros.api.application.dto.UpcomingInterviewResponse;
import org.springframework.stereotype.Component;

@Component
public class InterviewMapper {
    public void replace(InterviewRound interview, InterviewRequest request) {
        interview.setRoundName(request.roundName().trim());
        interview.setInterviewType(InterviewType.valueOf(request.interviewType()));
        interview.setScheduledAt(request.scheduledAt());
        interview.setStatus(InterviewStatus.valueOf(request.status()));
        interview.setInterviewerName(request.interviewerName());
        interview.setNotes(request.notes());
        interview.setFeedback(request.feedback());
        interview.setOutcome(request.outcome());
    }

    public InterviewResponse toResponse(InterviewRound interview) {
        return new InterviewResponse(interview.getId(), interview.getApplication().getId(), interview.getRoundName(),
                interview.getInterviewType(), interview.getScheduledAt(), interview.getStatus(),
                interview.getInterviewerName(), interview.getNotes(), interview.getFeedback(), interview.getOutcome(),
                interview.getVersion(), interview.getCreatedAt(), interview.getUpdatedAt());
    }

    public UpcomingInterviewResponse toUpcoming(InterviewRound interview) {
        return new UpcomingInterviewResponse(toResponse(interview), interview.getApplication().getCompanyName(),
                interview.getApplication().getJobTitle());
    }
}
