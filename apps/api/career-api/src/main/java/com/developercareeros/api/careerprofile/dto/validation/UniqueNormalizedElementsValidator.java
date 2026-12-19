package com.developercareeros.api.careerprofile.dto.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class UniqueNormalizedElementsValidator implements ConstraintValidator<UniqueNormalizedElements, Collection<String>> {

    @Override
    public boolean isValid(Collection<String> values, ConstraintValidatorContext context) {
        if (values == null) {
            return true;
        }
        Set<String> normalized = new HashSet<>();
        for (String value : values) {
            if (value != null && !normalized.add(value.trim().toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }
}
