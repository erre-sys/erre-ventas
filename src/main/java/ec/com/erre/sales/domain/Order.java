package ec.com.erre.sales.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An order of the counter, with its lines and its payments.
 *
 * @param number in the order they were taken; 0 while it is not stored
 * @param closedBy who delivered or cancelled it; null while open
 * @param cancelReason only when cancelled
 * @param audit who took it and when; null while it is not stored
 */
public record Order(
        UUID id,
        long number,
        OrderStatus status,
        UUID customerId,
        String note,
        List<OrderLine> lines,
        List<Payment> payments,
        String closedBy,
        Instant closedAt,
        String cancelReason,
        Audit audit) {

    public static final int LINES_MAX = 50;
    public static final int NOTE_MAX = 200;

    public Order {
        if (id == null || status == null) {
            throw new IllegalArgumentException("Order id and status are required");
        }
        lines = lines == null ? List.of() : List.copyOf(lines);
        payments = payments == null ? List.of() : List.copyOf(payments);
        if (lines.isEmpty() || lines.size() > LINES_MAX) {
            throw new IllegalArgumentException("An order has 1 to " + LINES_MAX + " lines");
        }
        if (note != null && (note.isBlank() || note.length() > NOTE_MAX)) {
            throw new IllegalArgumentException("Order note is up to " + NOTE_MAX);
        }
    }

    public BigDecimal total() {
        return lines.stream().map(OrderLine::total).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal base() {
        return lines.stream().map(OrderLine::base).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal vat() {
        return total().subtract(base());
    }

    public BigDecimal paid() {
        return payments.stream().map(Payment::amount).reduce(Money.ZERO, BigDecimal::add);
    }

    /** What is left to pay. */
    public BigDecimal balance() {
        return total().subtract(paid());
    }

    public boolean isOpen() {
        return status == OrderStatus.OPEN;
    }
}
