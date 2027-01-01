package ec.com.erre.sales;

import static ec.com.erre.sales.ApiTokens.admin;
import static ec.com.erre.sales.ApiTokens.cashier;
import static ec.com.erre.sales.ApiTokens.seller;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ec.com.erre.sales.domain.DishMode;
import ec.com.erre.sales.domain.MenuDish;
import ec.com.erre.sales.domain.port.DishCopyRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * The summary of a day end to end. The orders are taken, paid and delivered through the API; then
 * their times are moved to a day of June 2026, around midnight in Quito (UTC-5), to check which day
 * each one belongs to. Every test rolls back.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class SummaryApiTest {

    private static final LocalDate DAY = LocalDate.parse("2026-06-15");

    /** 23:59 of the 15th in Quito: the 16th in UTC, but the 15th for the business. */
    private static final Instant LAST_MINUTE = Instant.parse("2026-06-16T04:59:00Z");

    /** 00:01 of the 16th in Quito. */
    private static final Instant FIRST_MINUTE_NEXT_DAY = Instant.parse("2026-06-16T05:01:00Z");

    @Autowired WebApplicationContext context;
    @Autowired DishCopyRepository dishes;
    @Autowired JdbcClient jdbc;

    private MockMvc mvc;
    private UUID pasta;

    @BeforeEach
    void setUp() {
        mvc =
                MockMvcBuilders.webAppContextSetup(context)
                        .apply(SecurityMockMvcConfigurers.springSecurity())
                        .build();
        pasta = UUID.randomUUID();
        dishes.save(
                new MenuDish(
                        pasta,
                        "Pasta al pesto",
                        UUID.randomUUID(),
                        DishMode.TO_ORDER,
                        null,
                        new BigDecimal("300"),
                        "g",
                        new BigDecimal("6"),
                        15,
                        List.of(),
                        true,
                        true,
                        null,
                        Instant.now()));
    }

    private static MockHttpServletRequestBuilder send(
            MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body).with(csrf());
    }

    private String customer() throws Exception {
        var body =
                mvc.perform(
                                send(post("/customers"), "{\"name\": \"Ana\", \"active\": true}")
                                        .with(seller()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String take(String customerId, int quantity) throws Exception {
        var body =
                mvc.perform(
                                send(
                                                post("/orders"),
                                                """
                                                {"customerId": %s,
                                                 "lines": [{"dishId": "%s", "quantity": %d}]}
                                                """
                                                        .formatted(
                                                                customerId == null
                                                                        ? "null"
                                                                        : "\"" + customerId + "\"",
                                                                pasta,
                                                                quantity))
                                        .with(seller()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void pay(String id, String method, String amount) throws Exception {
        mvc.perform(
                        send(
                                        post("/orders/" + id + "/payments"),
                                        "{\"method\": \"%s\", \"amount\": \"%s\"}"
                                                .formatted(method, amount))
                                .with(cashier()))
                .andExpect(status().isCreated());
    }

    private void deliver(String id) throws Exception {
        mvc.perform(post("/orders/" + id + "/deliver").with(csrf()).with(cashier()))
                .andExpect(status().isOk());
    }

    /** Moves when an order was delivered and when its payments were received. */
    private void deliveredAt(String id, Instant delivered, Instant paid) {
        jdbc.sql("UPDATE sales_order SET closed_at = :at WHERE id = :id")
                .param("at", Timestamp.from(delivered))
                .param("id", UUID.fromString(id))
                .update();
        jdbc.sql("UPDATE payment SET created_at = :at WHERE order_id = :id")
                .param("at", Timestamp.from(paid))
                .param("id", UUID.fromString(id))
                .update();
    }

    private void paidAt(String id, String method, Instant at) {
        jdbc.sql("UPDATE payment SET created_at = :at WHERE order_id = :id AND method = :method")
                .param("at", Timestamp.from(at))
                .param("id", UUID.fromString(id))
                .param("method", method)
                .update();
    }

    @Test
    void aDayIsFromMidnightToMidnightInTheTimeZoneOfTheBusiness() throws Exception {
        var ana = customer();

        // Paid in cash and delivered at 23:59: of the 15th.
        var paid = take(null, 1);
        pay(paid, "CASH", "6");
        deliver(paid);
        deliveredAt(paid, LAST_MINUTE, LAST_MINUTE.minusSeconds(60));

        // A fiado of the 15th: 12.00, with 5.00 by transfer before delivering.
        var fiado = take(ana, 2);
        pay(fiado, "TRANSFER", "5");
        deliver(fiado);
        deliveredAt(
                fiado,
                Instant.parse("2026-06-15T15:00:00Z"),
                Instant.parse("2026-06-15T14:59:00Z"));
        // Ana pays 3.00 of it at 00:01 of the 16th: money of the 16th, the credit of the 15th
        // stays.
        pay(fiado, "CARD", "3");
        paidAt(fiado, "CARD", FIRST_MINUTE_NEXT_DAY);

        // Delivered at 00:01 of the 16th, all on credit.
        var next = take(ana, 1);
        deliver(next);
        deliveredAt(next, FIRST_MINUTE_NEXT_DAY, FIRST_MINUTE_NEXT_DAY);

        // A taken order that is not delivered is not sold.
        take(null, 3);

        mvc.perform(get("/summary").param("date", DAY.toString()).with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-06-15"))
                .andExpect(jsonPath("$.sold").value("18.00"))
                .andExpect(jsonPath("$.orders").value(2))
                .andExpect(jsonPath("$.averageTicket").value("9.00"))
                .andExpect(jsonPath("$.collected").value("11.00"))
                .andExpect(jsonPath("$.byMethod[0].method").value("CASH"))
                .andExpect(jsonPath("$.byMethod[0].amount").value("6.00"))
                .andExpect(jsonPath("$.byMethod[0].payments").value(1))
                .andExpect(jsonPath("$.byMethod[1].method").value("TRANSFER"))
                .andExpect(jsonPath("$.byMethod[1].amount").value("5.00"))
                .andExpect(jsonPath("$.byMethod[2].method").value("CARD"))
                .andExpect(jsonPath("$.byMethod[2].amount").value("0.00"))
                .andExpect(jsonPath("$.byMethod[2].payments").value(0))
                .andExpect(jsonPath("$.credit").value("7.00"))
                .andExpect(ApiContract.matches("DaySummary"));

        mvc.perform(get("/summary").param("date", DAY.plusDays(1).toString()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sold").value("6.00"))
                .andExpect(jsonPath("$.orders").value(1))
                .andExpect(jsonPath("$.collected").value("3.00"))
                .andExpect(jsonPath("$.byMethod[2].amount").value("3.00"))
                .andExpect(jsonPath("$.credit").value("6.00"));
    }

    @Test
    void aDayWithoutSalesIsAllZeros() throws Exception {
        mvc.perform(get("/summary").param("date", "2026-06-01").with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sold").value("0.00"))
                .andExpect(jsonPath("$.orders").value(0))
                .andExpect(jsonPath("$.averageTicket").value("0.00"))
                .andExpect(jsonPath("$.collected").value("0.00"))
                .andExpect(jsonPath("$.credit").value("0.00"))
                .andExpect(ApiContract.matches("DaySummary"));
    }

    @Test
    void withoutADateItIsTodayInQuito() throws Exception {
        var today = LocalDate.now(ZoneId.of("America/Guayaquil"));
        mvc.perform(get("/summary").with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(today.toString()))
                .andExpect(ApiContract.matches("DaySummary"));
    }

    @Test
    void aDateThatIsNotADateIsRefused() throws Exception {
        mvc.perform(get("/summary").param("date", "15/06/2026").with(cashier()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("date"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void theSellerDoesNotSeeTheMoneyOfTheCounter() throws Exception {
        mvc.perform(get("/summary").with(seller())).andExpect(status().isForbidden());
    }
}
