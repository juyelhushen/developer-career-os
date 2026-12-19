package com.developercareeros.api.careerprofile.dto.validation;

import com.developercareeros.api.careerprofile.dto.request.EducationRequest;
import com.developercareeros.api.careerprofile.dto.request.ProjectRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.LocalDate;

public class DateRangeValidator implements ConstraintValidator<ValidDateRange, Object> {

    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        LocalDate startDate;
        LocalDate endDate;
        if (value instanceof EducationRequest request) {
            startDate = request.startDate();
            endDate = request.endDate();
        } else if (value instanceof ProjectRequest request) {
            startDate = request.startDate();
            endDate = request.endDate();
        } else {
            return true;
        }
        return startDate == null || endDate == null || !endDate.isBefore(startDate);
    }
}
