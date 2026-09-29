package com.schoolmanagement.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.regex.Pattern;

/**
 * A phone number as people write one: digits with optional spaces, dashes,
 * brackets and one leading +, holding 7 to 15 digits (the international
 * maximum).
 *
 * <p>Counting digits is what the earlier "right characters, up to 30 long"
 * rule missed: "+91 98450 12345+91 98450 12345" passed it. Blank is allowed;
 * pair with {@code @NotBlank} where the number is required.
 */
@Documented
@Constraint(validatedBy = PhoneNumber.Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface PhoneNumber {

    String message() default "Enter a valid phone number";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<PhoneNumber, String> {

        private static final Pattern SHAPE = Pattern.compile("^\\+?[0-9 ()\\-]+$");

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null || value.isBlank()) {
                return true;
            }
            if (!SHAPE.matcher(value.trim()).matches()) {
                return false;
            }
            long digits = value.chars().filter(Character::isDigit).count();
            return digits >= 7 && digits <= 15;
        }
    }
}
