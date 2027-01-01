package ec.com.erre.sales.domain.port;

import ec.com.erre.sales.domain.DaySummary;
import java.time.Instant;
import java.time.LocalDate;

/** The sums of a day, from the orders and payments already stored. */
public interface SummaryRepository {

    /**
     * @param from the start of the day, included
     * @param to the start of the next day, excluded
     */
    DaySummary summarize(LocalDate date, Instant from, Instant to);
}
