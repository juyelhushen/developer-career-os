package com.developercareeros.api.careerprofile.dto.validation;

import com.developercareeros.api.careerprofile.dto.request.CareerPreferenceRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class SalaryRangeValidator implements ConstraintValidator<ValidSalaryRange, CareerPreferenceRequest> {

    @Override
    public boolean isValid(CareerPreferenceRequest request, ConstraintValidatorContext context) {
        return request == null
                || request.minimumSalary() == null
                || request.maximumSalary() == null
                || request.maximumSalary().compareTo(request.minimumSalary()) >= 0;
    }
}
