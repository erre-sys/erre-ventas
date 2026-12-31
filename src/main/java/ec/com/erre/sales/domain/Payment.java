package ec.com.erre.sales.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Money received for an order.
 *
 * @param received only in cash: what was handed over, at least the amount
 * @param reference of a transfer or a card voucher
 * @param createdBy null for a payment that is not stored yet
 */
public record Payment(
        UUID id,
        PaymentMethod method,
        BigDecimal amount,
        BigDecimal received,
        String reference,
        String createdBy,
        Instant createdAt) {

    public static final int REFERENCE_MAX = 60;

    public Payment {
        if (id == null || method == null || !Money.isPositive(amount)) {
            throw new IllegalArgumentException(
                    "Payment id, method and an amount above 0 are required");
        }
        amount = Money.of(amount);
        if (received != null) {
            if (method != PaymentMethod.CASH || received.compareTo(amount) < 0) {
                throw new IllegalArgumentException(
                        "Only cash has a received amount, at least the amount");
            }
            received = Money.of(received);
        }
        if (reference != null && (reference.isBlank() || reference.length() > REFERENCE_MAX)) {
            throw new IllegalArgumentException("Payment reference is up to " + REFERENCE_MAX);
        }
    }

    /** The change of a cash payment; null when nothing more was received. */
    public BigDecimal change() {
        return received == null ? null : received.subtract(amount);
    }
}
