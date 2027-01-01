package ec.com.erre.sales.infrastructure.out.persistence;

import ec.com.erre.sales.domain.DaySummary;
import ec.com.erre.sales.domain.Money;
import ec.com.erre.sales.domain.PaymentMethod;
import ec.com.erre.sales.domain.port.SummaryRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adapter of the summary of a day, in SQL. What was still owed at delivery is the total minus the
 * payments received up to that moment: later payments of the fiado do not change it.
 */
@Repository
class JdbcSummaryRepository implements SummaryRepository {

    private static final String DELIVERED =
            "SELECT COUNT(*) AS orders, COALESCE(SUM(o.total), 0) AS sold,"
                    + " COALESCE(SUM(o.total - (SELECT COALESCE(SUM(p.amount), 0) FROM payment p"
                    + " WHERE p.order_id = o.id AND p.created_at <= o.closed_at)), 0) AS credit"
                    + " FROM sales_order o"
                    + " WHERE o.status = 'DELIVERED' AND o.closed_at >= :from AND o.closed_at < :to";

    private static final String COLLECTED =
            "SELECT p.method, SUM(p.amount) AS amount, COUNT(*) AS payments FROM payment p"
                    + " WHERE p.created_at >= :from AND p.created_at < :to GROUP BY p.method";

    private final JdbcClient jdbc;

    JdbcSummaryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public DaySummary summarize(LocalDate date, Instant from, Instant to) {
        var collected = new EnumMap<PaymentMethod, DaySummary.Collected>(PaymentMethod.class);
        jdbc.sql(COLLECTED)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(row -> {
                    collected.put(
                            PaymentMethod.valueOf(row.getString("method")),
                            new DaySummary.Collected(
                                    Money.of(row.getBigDecimal("amount")), row.getInt("payments")));
                });
        return jdbc.sql(DELIVERED)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query((row, number) ->
                        new DaySummary(
                                date,
                                Money.of(row.getBigDecimal("sold")),
                                row.getInt("orders"),
                                collected,
                                Money.of(row.getBigDecimal("credit"))))
                .single();
    }
}
