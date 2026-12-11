package com.miniwallet.wallet.web;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A naira amount that can be moved in one transaction: required, positive, at most 2 decimal
 * places (10.005 is rejected, not rounded) and at most ₦1,000,000.00.
 *
 * <p>The same rule is enforced again in {@code Money.transactionAmount}. This annotation exists so
 * that clients get field-level validation errors.
 */
@NotNull(message = "is required")
@Positive(message = "must be greater than 0")
@Digits(integer = 7, fraction = 2, message = "must have at most 2 decimal places")
@DecimalMax(value = "1000000.00", message = "must not exceed 1000000.00")
@Documented
@Constraint(validatedBy = {})
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface TransactionAmount {

    String message() default "is not a valid amount";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
