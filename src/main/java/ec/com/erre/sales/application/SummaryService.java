package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.DaySummary;
import ec.com.erre.sales.domain.port.SummaryRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The summary of a day of the counter. A day runs from 00:00 to 00:00 of the next day in the time
 * zone of the business ({@code erre.time-zone}), not in UTC: an order of 23:59 in Quito is of that
 * day, although in UTC it is already the next one.
 */
@Service
@Transactional(readOnly = true)
public class SummaryService {

    private final SummaryRepository summaries;
    private final Clock clock;
    private final ZoneId zone;

    public SummaryService(SummaryRepository summaries, Clock clock, ZoneId zone) {
        this.summaries = summaries;
        this.clock = clock;
        this.zone = zone;
    }

    /**
     * @param date the day; null for today
     */
    public DaySummary of(LocalDate date) {
        var day = date == null ? LocalDate.now(clock.withZone(zone)) : date;
        return summaries.summarize(
                day,
                day.atStartOfDay(zone).toInstant(),
                day.plusDays(1).atStartOfDay(zone).toInstant());
    }
}
