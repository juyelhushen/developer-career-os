package com.developercareeros.api.careerprofile.dto.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Constraint(validatedBy = SalaryRangeValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidSalaryRange {

    String message() default "maximum salary must be greater than or equal to minimum salary";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
