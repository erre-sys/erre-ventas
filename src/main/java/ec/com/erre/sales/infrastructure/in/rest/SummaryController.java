package ec.com.erre.sales.infrastructure.in.rest;

import ec.com.erre.sales.application.SummaryService;
import ec.com.erre.sales.infrastructure.in.rest.SalesResponses.DaySummaryResponse;
import ec.com.erre.sales.infrastructure.security.Permissions;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The summary of a day of the counter, for the start page and, later, the closing of the day. */
@RestController
public class SummaryController {

    private final SummaryService summaries;

    public SummaryController(SummaryService summaries) {
        this.summaries = summaries;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('" + Permissions.SALES_SUMMARY + "')")
    public DaySummaryResponse summary(
            @RequestParam(name = "date", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate date) {
        return DaySummaryResponse.from(summaries.of(date));
    }
}
