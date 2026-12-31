package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.PaymentMethod;
import java.math.BigDecimal;

/**
 * What the cashier records of a payment.
 *
 * @param received only in cash: what was handed over
 * @param reference already trimmed; null when there is none
 */
public record PaymentInput(
        PaymentMethod method, BigDecimal amount, BigDecimal received, String reference) {}
