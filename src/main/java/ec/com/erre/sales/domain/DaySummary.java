package ec.com.erre.sales.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

/**
 * What a day of the counter sold, collected and gave on credit, in the time zone of the business.
 *
 * <ul>
 *   <li><b>Sold</b>: the orders delivered that day, whenever they were taken.
 *   <li><b>Collected</b>: the payments received that day, by method; they include payments of
 *       fiados of other days, because that money also entered the counter.
 *   <li><b>Credit</b>: what the orders delivered that day still owed when they were delivered.
 * </ul>
 *
 * @param orders how many orders were delivered
 * @param collected every method, even those without payments
 */
public record DaySummary(
        LocalDate date,
        BigDecimal sold,
        int orders,
        Map<PaymentMethod, Collected> collected,
        BigDecimal credit) {

    /** The money of one method: its total and how many payments. */
    public record Collected(BigDecimal amount, int payments) {

        public static final Collected NONE = new Collected(Money.ZERO, 0);
    }

    public DaySummary {
        var all = new EnumMap<PaymentMethod, Collected>(PaymentMethod.class);
        for (var method : PaymentMethod.values()) {
            all.put(method, collected.getOrDefault(method, Collected.NONE));
        }
        collected = Map.copyOf(all);
    }

    /** What an order was worth on average; zero without orders. */
    public BigDecimal averageTicket() {
        return orders == 0
                ? Money.ZERO
                : sold.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP);
    }

    /** All the money received that day. */
    public BigDecimal collectedTotal() {
        return collected.values().stream()
                .map(Collected::amount)
                .reduce(Money.ZERO, BigDecimal::add);
    }
}
