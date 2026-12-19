package com.developercareeros.api.careerprofile.dto.validation;

import com.developercareeros.api.careerprofile.dto.request.WorkExperienceRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class EmploymentDatesValidator implements ConstraintValidator<ValidEmploymentDates, WorkExperienceRequest> {

    @Override
    public boolean isValid(WorkExperienceRequest request, ConstraintValidatorContext context) {
        if (request == null) {
            return true;
        }
        return (request.endDate() == null || request.startDate() == null
                || !request.endDate().isBefore(request.startDate()))
                && (!request.currentlyWorking() || request.endDate() == null);
    }
}
