package com.developercareeros.api.careerprofile.dto.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Constraint(validatedBy = EmploymentDatesValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidEmploymentDates {

    String message() default "end date must not precede start date, and current employment cannot have an end date";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
