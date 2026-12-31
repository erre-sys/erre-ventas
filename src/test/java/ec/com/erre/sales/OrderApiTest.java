package ec.com.erre.sales;

import static ec.com.erre.sales.ApiTokens.admin;
import static ec.com.erre.sales.ApiTokens.cashier;
import static ec.com.erre.sales.ApiTokens.seller;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ec.com.erre.sales.domain.DishMode;
import ec.com.erre.sales.domain.MenuDish;
import ec.com.erre.sales.domain.port.DishCopyRepository;
import java.math.BigDecimal;
import java.time.Instant;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.ForwardedHeaderFilter;

/**
 * The counter end to end (security, validation, use cases, PostgreSQL), each response checked
 * against the contract. The copy of the catalog is filled directly, as its events would. Every test
 * rolls back.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class OrderApiTest {

    @Autowired WebApplicationContext context;
    @Autowired DishCopyRepository dishes;
    @Autowired JdbcClient jdbc;

    private MockMvc mvc;
    private UUID sandwich;
    private UUID cheese;
    private UUID pasta;

    @BeforeEach
    void setUp() {
        mvc =
                MockMvcBuilders.webAppContextSetup(context)
                        .addFilters(new ForwardedHeaderFilter())
                        .apply(SecurityMockMvcConfigurers.springSecurity())
                        .build();
        sandwich = UUID.randomUUID();
        cheese = UUID.randomUUID();
        dishes.save(
                new MenuDish(
                        sandwich,
                        "Sanduche de albóndigas",
                        UUID.randomUUID(),
                        DishMode.BATCH,
                        UUID.randomUUID(),
                        new BigDecimal("250"),
                        "g",
                        new BigDecimal("4.50"),
                        15,
                        List.of(
                                new MenuDish.Extra(
                                        cheese,
                                        "Doble queso",
                                        new BigDecimal("0.75"),
                                        UUID.randomUUID(),
                                        true)),
                        true,
                        true,
                        5,
                        Instant.now()));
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

    private String order(UUID customerId, int quantity) {
        return """
        {"customerId": %s, "note": " Para llevar ",
         "lines": [{"dishId": "%s", "quantity": %d, "extraIds": ["%s"]}]}
        """
                .formatted(
                        customerId == null ? "null" : "\"" + customerId + "\"",
                        sandwich,
                        quantity,
                        cheese);
    }

    private String take(UUID customerId, int quantity) throws Exception {
        var body =
                mvc.perform(send(post("/orders"), order(customerId, quantity)).with(seller()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void pay(String id, String body, RequestPostProcessor who) throws Exception {
        mvc.perform(send(post("/orders/" + id + "/payments"), body).with(who))
                .andExpect(status().isCreated());
    }

    private UUID customer(String name) throws Exception {
        var body =
                mvc.perform(
                                send(
                                                post("/customers"),
                                                """
                                                {"name": "%s", "phone": "0991234567",
                                                 "active": true}
                                                """
                                                        .formatted(name))
                                        .with(seller()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    // --- Taking an order -----------------------------------------------------------------------

    @Test
    void aSellerTakesAnOrderAtThePricesOfTheCatalog() throws Exception {
        mvc.perform(send(post("/orders"), order(null, 2)).with(seller()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("http://localhost/orders/")))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.note").value("Para llevar"))
                .andExpect(jsonPath("$.lines[0].name").value("Sanduche de albóndigas"))
                .andExpect(jsonPath("$.lines[0].unitPrice").value("4.50"))
                .andExpect(jsonPath("$.lines[0].extras[0].name").value("Doble queso"))
                .andExpect(jsonPath("$.lines[0].total").value("10.50"))
                .andExpect(jsonPath("$.totals.total").value("10.50"))
                .andExpect(jsonPath("$.totals.base").value("9.13"))
                .andExpect(jsonPath("$.totals.vat").value("1.37"))
                .andExpect(jsonPath("$.paid").value("0.00"))
                .andExpect(jsonPath("$.balance").value("10.50"))
                .andExpect(jsonPath("$.customer").value(nullValue()))
                .andExpect(jsonPath("$.createdBy").value("vendedor1"))
                .andExpect(ApiContract.matches("Order"));
    }

    @Test
    void moreThanThePortionsInStockIsRefused() throws Exception {
        mvc.perform(send(post("/orders"), order(null, 6)).with(seller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines[0].quantity"))
                .andExpect(
                        jsonPath("$.errors[0].message")
                                .value("No hay suficientes porciones en inventario."))
                .andExpect(ApiContract.matches("Problem"));
        mvc.perform(
                        send(
                                        post("/orders"),
                                        """
                                        {"lines": [{"dishId": "%s", "quantity": 3},
                                                   {"dishId": "%s", "quantity": 3}]}
                                        """
                                                .formatted(sandwich, sandwich))
                                .with(seller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines[1].quantity"));
    }

    @Test
    void aDishThatIsNotInTheMenuOrAnExtraOfAnotherDishIsRefused() throws Exception {
        mvc.perform(
                        send(
                                        post("/orders"),
                                        """
                                        {"lines": [{"dishId": "%s", "quantity": 1}]}
                                        """
                                                .formatted(UUID.randomUUID()))
                                .with(seller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines[0].dishId"));
        mvc.perform(
                        send(
                                        post("/orders"),
                                        """
                                        {"lines": [{"dishId": "%s", "quantity": 1,
                                                    "extraIds": ["%s"]}]}
                                        """
                                                .formatted(pasta, cheese))
                                .with(seller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines[0].extraIds"));
    }

    // --- Paying ------------------------------------------------------------------------------

    @Test
    void anOrderIsPaidWithSeveralMethodsAndTheChangeIsShown() throws Exception {
        var id = take(null, 2);

        pay(
                id,
                "{\"method\": \"CARD\", \"amount\": \"5\", \"reference\": \"Voucher 123\"}",
                cashier());
        mvc.perform(
                        send(
                                        post("/orders/" + id + "/payments"),
                                        "{\"method\": \"CASH\", \"amount\": \"5.50\", \"received\": \"10\"}")
                                .with(cashier()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payments", hasSize(2)))
                .andExpect(jsonPath("$.payments[0].method").value("CARD"))
                .andExpect(jsonPath("$.payments[0].change").value(nullValue()))
                .andExpect(jsonPath("$.payments[1].received").value("10.00"))
                .andExpect(jsonPath("$.payments[1].change").value("4.50"))
                .andExpect(jsonPath("$.paid").value("10.50"))
                .andExpect(jsonPath("$.balance").value("0.00"))
                .andExpect(ApiContract.matches("Order"));
    }

    @Test
    void aPaymentOfMoreThanWhatIsLeftOrByASellerIsRefused() throws Exception {
        var id = take(null, 1);

        mvc.perform(
                        send(
                                        post("/orders/" + id + "/payments"),
                                        "{\"method\": \"CASH\", \"amount\": \"6\"}")
                                .with(cashier()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("amount"));
        mvc.perform(
                        send(
                                        post("/orders/" + id + "/payments"),
                                        "{\"method\": \"CARD\", \"amount\": \"1\", \"received\": \"2\"}")
                                .with(cashier()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("received"));
        mvc.perform(
                        send(
                                        post("/orders/" + id + "/payments"),
                                        "{\"method\": \"CASH\", \"amount\": \"1\"}")
                                .with(seller()))
                .andExpect(status().isForbidden());
    }

    // --- Delivering and fiados ---------------------------------------------------------------

    @Test
    void anOrderWithSomethingLeftToPayNeedsACustomerToBeDelivered() throws Exception {
        var id = take(null, 1);

        mvc.perform(post("/orders/" + id + "/deliver").with(csrf()).with(cashier()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CREDIT_WITHOUT_CUSTOMER"))
                .andExpect(jsonPath("$.errors[0].field").value("customerId"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void aFiadoIsOwedByItsCustomerUntilItIsPaid() throws Exception {
        var maria = customer("María Pérez");
        var id = take(maria, 1);

        mvc.perform(post("/orders/" + id + "/deliver").with(csrf()).with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.deliveredBy").value("cajero1"))
                .andExpect(jsonPath("$.customer.name").value("María Pérez"))
                .andExpect(ApiContract.matches("Order"));
        mvc.perform(get("/customers/" + maria).with(seller()))
                .andExpect(jsonPath("$.balance").value("5.25"))
                .andExpect(ApiContract.matches("Customer"));
        mvc.perform(get("/customers").param("withBalance", "true").with(seller()))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(ApiContract.matches("CustomerPage"));

        pay(id, "{\"method\": \"TRANSFER\", \"amount\": \"5.25\"}", cashier());

        mvc.perform(get("/customers/" + maria).with(seller()))
                .andExpect(jsonPath("$.balance").value("0.00"));
        mvc.perform(
                        send(
                                        post("/orders/" + id + "/payments"),
                                        "{\"method\": \"CASH\", \"amount\": \"1\"}")
                                .with(cashier()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_OPEN"));
    }

    @Test
    void aDeliveredOrderNoLongerChanges() throws Exception {
        var id = take(null, 1);
        pay(id, "{\"method\": \"CASH\", \"amount\": \"5.25\"}", cashier());
        mvc.perform(post("/orders/" + id + "/deliver").with(csrf()).with(admin()))
                .andExpect(status().isOk());

        mvc.perform(send(put("/orders/" + id), order(null, 1)).with(seller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_OPEN"));
        mvc.perform(
                        send(post("/orders/" + id + "/cancel"), "{\"reason\": \"Tarde\"}")
                                .with(cashier()))
                .andExpect(status().isConflict());
    }

    @Test
    void deliveringTellsInventoryWhatTheOrderUsed() throws Exception {
        var id = take(null, 2);
        pay(id, "{\"method\": \"CASH\", \"amount\": \"10.50\"}", cashier());
        mvc.perform(post("/orders/" + id + "/deliver").with(csrf()).with(cashier()))
                .andExpect(status().isOk());

        var quantity =
                jdbc.sql(
                                """
                                SELECT payload -> 'data' -> 'lines' -> 0 ->> 'quantity' FROM outbox
                                WHERE type = 'sales.order.delivered'
                                  AND payload -> 'data' ->> 'orderId' = :id
                                """)
                        .param("id", id)
                        .query(String.class)
                        .single();
        assertThat(quantity).isEqualTo("2");
    }

    // --- Changing and cancelling
    // ------------------------------------------------------------------

    @Test
    void anOpenOrderIsChangedButNotBelowWhatWasPaid() throws Exception {
        var id = take(null, 2);
        pay(id, "{\"method\": \"CASH\", \"amount\": \"8\"}", cashier());

        mvc.perform(send(put("/orders/" + id), order(null, 1)).with(seller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines"));
        mvc.perform(send(put("/orders/" + id), order(null, 3)).with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.total").value("15.75"))
                .andExpect(jsonPath("$.balance").value("7.75"));
    }

    @Test
    void onlyAnOpenOrderWithoutPaymentsIsCancelled() throws Exception {
        var paidOne = take(null, 1);
        pay(paidOne, "{\"method\": \"CASH\", \"amount\": \"1\"}", cashier());
        mvc.perform(
                        send(post("/orders/" + paidOne + "/cancel"), "{\"reason\": \"No vino\"}")
                                .with(cashier()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("reason"));

        var id = take(null, 1);
        mvc.perform(
                        send(post("/orders/" + id + "/cancel"), "{\"reason\": \" No vino \"}")
                                .with(seller()))
                .andExpect(status().isForbidden());
        mvc.perform(
                        send(post("/orders/" + id + "/cancel"), "{\"reason\": \" No vino \"}")
                                .with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelReason").value("No vino"))
                .andExpect(jsonPath("$.cancelledBy").value("cajero1"));
    }

    // --- Lists ---------------------------------------------------------------------------------

    @Test
    void theMenuShowsTheActiveDishesWithTheirExtras() throws Exception {
        mvc.perform(get("/menu").with(seller()))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[?(@.name == 'Sanduche de albóndigas')].portionsInStock")
                                .value(5))
                .andExpect(ApiContract.matches("Menu"));
    }

    @Test
    void theOrdersAreListedNewestFirst() throws Exception {
        take(null, 1);
        take(null, 2);

        mvc.perform(get("/orders").param("status", "OPEN").with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].total").value("10.50"))
                .andExpect(ApiContract.matches("OrderPage"));
    }

    @Test
    void aCustomerWithAWrongPhoneIsRefused() throws Exception {
        mvc.perform(
                        send(
                                        post("/customers"),
                                        "{\"name\": \"Ana\", \"phone\": \"12\", \"active\": true}")
                                .with(seller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("phone"));
    }
}
