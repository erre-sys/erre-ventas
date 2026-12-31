package ec.com.erre.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.com.erre.sales.application.MenuCopy.DishChanged;
import ec.com.erre.sales.application.OrderInput;
import ec.com.erre.sales.application.OrderService;
import ec.com.erre.sales.application.PaymentInput;
import ec.com.erre.sales.domain.PaymentMethod;
import ec.com.erre.sales.domain.port.DishCopyRepository;
import ec.com.erre.sales.infrastructure.messaging.EventEnvelope;
import ec.com.erre.sales.infrastructure.messaging.EventMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * The copy of the catalog fed by real events and the delivered order announced (ADR 0031), with
 * PostgreSQL and RabbitMQ.
 */
@Import(EventsTestConfiguration.class)
@SpringBootTest(
        properties = {
            "erre.events.enabled=true",
            "erre.events.queue=" + EventsTestConfiguration.QUEUE,
            "erre.events.retry-backoff=50ms,50ms,50ms",
            "erre.events.relay-interval-ms=100"
        })
class SalesEventsTest {

    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired RabbitTemplate rabbit;
    @Autowired EventMapper mapper;
    @Autowired DishCopyRepository dishes;
    @Autowired OrderService orders;

    private void send(Instant occurredAt, Object data) {
        var id = UUID.randomUUID();
        var event =
                new EventEnvelope(
                        id,
                        "catalog.dish.changed",
                        1,
                        occurredAt,
                        "erre-dev",
                        mapper.json().valueToTree(data));
        rabbit.send(
                "erre.eventos",
                "catalog.dish.changed",
                MessageBuilder.withBody(mapper.json().writeValueAsBytes(event))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(id.toString())
                        .build());
    }

    private static DishChanged dish(UUID id, String name, String price, Integer portions) {
        return new DishChanged(
                id,
                name,
                UUID.randomUUID(),
                "BATCH",
                UUID.randomUUID(),
                new DishChanged.Portion("250", "g"),
                price,
                15,
                List.of(),
                true,
                true,
                portions);
    }

    @Test
    void aDishOfTheCatalogArrivesInTheMenuAndAnOlderStateIsIgnored() {
        var id = UUID.randomUUID();
        var now = Instant.now();

        send(now, dish(id, "Lasaña", "6.00", 4));
        send(now.minusSeconds(60), dish(id, "Lasaña vieja", "5.00", 1));
        var marker = UUID.randomUUID();
        send(now, dish(marker, "Marca", "1.00", 1));

        await().atMost(WAIT).until(() -> !dishes.findByIds(List.of(marker)).isEmpty());
        var copied = dishes.findByIds(List.of(id)).get(id);
        assertThat(copied.name()).isEqualTo("Lasaña");
        assertThat(copied.price()).isEqualByComparingTo("6.00");
        assertThat(copied.portionsInStock()).isEqualTo(4);
    }

    @Test
    void aDeliveredOrderIsAnnouncedWithWhatItUsed() {
        var id = UUID.randomUUID();
        send(Instant.now(), dish(id, "Sanduche", "4.50", 3));
        await().atMost(WAIT).until(() -> !dishes.findByIds(List.of(id)).isEmpty());

        var order =
                orders.create(
                        new OrderInput(null, null, List.of(new OrderInput.LineInput(id, 2, null))));
        orders.pay(
                order.order().id(),
                new PaymentInput(PaymentMethod.CASH, new BigDecimal("9.00"), null, null));
        orders.deliver(order.order().id());

        var deadline = Instant.now().plus(WAIT);
        EventEnvelope delivered = null;
        while (delivered == null && Instant.now().isBefore(deadline)) {
            var message = rabbit.receive(EventsTestConfiguration.KITCHEN, 1000);
            if (message != null) {
                var event = mapper.json().readValue(message.getBody(), EventEnvelope.class);
                if (event.data().get("orderId").asString().equals(order.order().id().toString())) {
                    delivered = event;
                }
            }
        }
        assertThat(delivered).isNotNull();
        assertThat(delivered.type()).isEqualTo(OrderService.ORDER_DELIVERED);
        var line = delivered.data().get("lines").get(0);
        assertThat(line.get("dishId").asString()).isEqualTo(id.toString());
        assertThat(line.get("mode").asString()).isEqualTo("BATCH");
        assertThat(line.get("quantity").asInt()).isEqualTo(2);
        assertThat(line.get("portion").get("quantity").asString()).isEqualTo("250");
    }
}
