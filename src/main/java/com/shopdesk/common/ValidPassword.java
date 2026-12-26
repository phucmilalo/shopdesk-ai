package com.shopdesk.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * Mật khẩu từ 8 ký tự và tối đa 72 byte. BCrypt không nhận quá 72 byte,
 * mà một chữ tiếng Việt có dấu chiếm 2-3 byte, nên phải đếm byte thay vì ký tự.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidPassword.Validator.class)
public @interface ValidPassword {

    String message() default "Mật khẩu cần ít nhất 8 ký tự và không quá 72 byte";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<ValidPassword, String> {

        @Override
        public boolean isValid(String password, ConstraintValidatorContext context) {
            return password != null
                    && password.length() >= 8
                    && password.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }
}
