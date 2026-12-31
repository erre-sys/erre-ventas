package ec.com.erre.sales.infrastructure.out.persistence;

import ec.com.erre.sales.domain.Audit;
import ec.com.erre.sales.domain.DishMode;
import ec.com.erre.sales.domain.Order;
import ec.com.erre.sales.domain.OrderLine;
import ec.com.erre.sales.domain.OrderStatus;
import ec.com.erre.sales.domain.Payment;
import ec.com.erre.sales.domain.PaymentMethod;
import ec.com.erre.sales.domain.port.OrderRepository;
import ec.com.erre.sales.domain.port.OrderSearch;
import ec.com.erre.sales.domain.port.ResultPage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.AuditorAware;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adapter of the orders, in SQL. An order is read with its lines, extras and payments in four
 * queries for any number of orders. Its total and what was paid are kept on the order, so the
 * balance of a customer is one sum.
 */
@Repository
class JdbcOrderRepository implements OrderRepository {

    private final JdbcClient jdbc;
    private final AuditorAware<String> auditor;
    private final Clock clock;

    JdbcOrderRepository(JdbcClient jdbc, AuditorAware<String> auditor, Clock clock) {
        this.jdbc = jdbc;
        this.auditor = auditor;
        this.clock = clock;
    }

    @Override
    public ResultPage<Order> search(OrderSearch search) {
        var found =
                new SqlSearch()
                        .equal("o.status", search.status())
                        .equal("o.customer_id", search.customerId())
                        .condition(
                                "(o.total > o.paid) = :withBalance",
                                "withBalance",
                                search.withBalance())
                        .page(
                                jdbc,
                                "SELECT o.* FROM sales_order o",
                                " FROM sales_order o",
                                "o.created_at DESC, o.id",
                                search.page(),
                                search.size(),
                                (row, number) -> row(row));
        return new ResultPage<>(
                complete(found.content()), found.page(), found.size(), found.totalElements());
    }

    @Override
    public Optional<Order> findById(UUID id) {
        return complete(
                        jdbc.sql("SELECT * FROM sales_order WHERE id = :id")
                                .param("id", id)
                                .query((row, number) -> row(row))
                                .list())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<Order> lock(UUID id) {
        return complete(
                        jdbc.sql("SELECT * FROM sales_order WHERE id = :id FOR UPDATE")
                                .param("id", id)
                                .query((row, number) -> row(row))
                                .list())
                .stream()
                .findFirst();
    }

    @Override
    public Order add(Order order) {
        jdbc.sql(
                        """
                        INSERT INTO sales_order
                            (id, number, status, customer_id, note, total, paid,
                             created_by, created_at)
                        VALUES (:id, nextval('sales_order_number_seq'), :status, :customerId,
                                :note, :total, 0, :who, :now)
                        """)
                .param("id", order.id())
                .param("status", order.status().name())
                .param("customerId", order.customerId())
                .param("note", order.note())
                .param("total", order.total())
                .param("who", currentUser())
                .param("now", Timestamp.from(clock.instant()))
                .update();
        saveLines(order);
        return findById(order.id()).orElseThrow();
    }

    @Override
    public Order replace(Order order) {
        jdbc.sql(
                        """
                        UPDATE sales_order SET customer_id = :customerId, note = :note,
                            total = :total
                        WHERE id = :id
                        """)
                .param("id", order.id())
                .param("customerId", order.customerId())
                .param("note", order.note())
                .param("total", order.total())
                .update();
        jdbc.sql("DELETE FROM order_line WHERE order_id = :id").param("id", order.id()).update();
        saveLines(order);
        return findById(order.id()).orElseThrow();
    }

    @Override
    public void addPayment(UUID orderId, Payment payment) {
        jdbc.sql(
                        """
                        INSERT INTO payment
                            (id, order_id, method, amount, received, reference, created_by,
                             created_at)
                        VALUES (:id, :orderId, :method, :amount, :received, :reference, :who,
                                :now)
                        """)
                .param("id", payment.id())
                .param("orderId", orderId)
                .param("method", payment.method().name())
                .param("amount", payment.amount())
                .param("received", payment.received())
                .param("reference", payment.reference())
                .param("who", currentUser())
                .param("now", Timestamp.from(clock.instant()))
                .update();
        jdbc.sql("UPDATE sales_order SET paid = paid + :amount WHERE id = :id")
                .param("id", orderId)
                .param("amount", payment.amount())
                .update();
    }

    @Override
    public void close(UUID orderId, OrderStatus status, String cancelReason) {
        jdbc.sql(
                        """
                        UPDATE sales_order SET status = :status, closed_by = :who,
                            closed_at = :now, cancel_reason = :reason
                        WHERE id = :id
                        """)
                .param("id", orderId)
                .param("status", status.name())
                .param("who", currentUser())
                .param("now", Timestamp.from(clock.instant()))
                .param("reason", cancelReason)
                .update();
    }

    private void saveLines(Order order) {
        var lines = order.lines();
        for (int position = 0; position < lines.size(); position++) {
            var line = lines.get(position);
            jdbc.sql(
                            """
                            INSERT INTO order_line
                                (order_id, position, dish_id, name, quantity, unit_price, vat_rate,
                                 recipe_id, mode, produced_item_id, portion_quantity, portion_unit)
                            VALUES (:orderId, :position, :dishId, :name, :quantity, :unitPrice,
                                    :vatRate, :recipeId, :mode, :producedItemId, :portionQuantity,
                                    :portionUnit)
                            """)
                    .param("orderId", order.id())
                    .param("position", position)
                    .param("dishId", line.dishId())
                    .param("name", line.name())
                    .param("quantity", line.quantity())
                    .param("unitPrice", line.unitPrice())
                    .param("vatRate", line.vatRate())
                    .param("recipeId", line.dish().recipeId())
                    .param("mode", line.dish().mode().name())
                    .param("producedItemId", line.dish().producedItemId())
                    .param("portionQuantity", line.dish().portionQuantity())
                    .param("portionUnit", line.dish().portionUnit())
                    .update();
            var extras = line.extras();
            for (int index = 0; index < extras.size(); index++) {
                var extra = extras.get(index);
                jdbc.sql(
                                """
                                INSERT INTO order_line_extra
                                    (order_id, line_position, position, extra_id, name, price,
                                     recipe_id)
                                VALUES (:orderId, :linePosition, :position, :extraId, :name,
                                        :price, :recipeId)
                                """)
                        .param("orderId", order.id())
                        .param("linePosition", position)
                        .param("position", index)
                        .param("extraId", extra.extraId())
                        .param("name", extra.name())
                        .param("price", extra.price())
                        .param("recipeId", extra.recipeId())
                        .update();
            }
        }
    }

    /** The lines, their extras and the payments of the orders, in three queries for all. */
    private List<Order> complete(List<Row> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        var ids = rows.stream().map(Row::id).toList();
        var extras = new HashMap<String, List<OrderLine.LineExtra>>();
        jdbc.sql(
                        """
                        SELECT * FROM order_line_extra WHERE order_id IN (:ids)
                        ORDER BY order_id, line_position, position
                        """)
                .param("ids", ids)
                .query(row -> {
                    extras.computeIfAbsent(
                                    row.getObject("order_id", UUID.class)
                                            + "/"
                                            + row.getInt("line_position"),
                                    key -> new ArrayList<>())
                            .add(
                                    new OrderLine.LineExtra(
                                            row.getObject("extra_id", UUID.class),
                                            row.getString("name"),
                                            row.getBigDecimal("price"),
                                            row.getObject("recipe_id", UUID.class)));
                });
        var lines = new HashMap<UUID, List<OrderLine>>();
        jdbc.sql("SELECT * FROM order_line WHERE order_id IN (:ids) ORDER BY order_id, position")
                .param("ids", ids)
                .query(row -> {
                    var orderId = row.getObject("order_id", UUID.class);
                    lines.computeIfAbsent(orderId, key -> new ArrayList<>())
                            .add(
                                    new OrderLine(
                                            row.getObject("dish_id", UUID.class),
                                            row.getString("name"),
                                            row.getInt("quantity"),
                                            row.getBigDecimal("unit_price"),
                                            row.getInt("vat_rate"),
                                            extras.getOrDefault(
                                                    orderId + "/" + row.getInt("position"),
                                                    List.of()),
                                            new OrderLine.Made(
                                                    row.getObject("recipe_id", UUID.class),
                                                    DishMode.valueOf(row.getString("mode")),
                                                    row.getObject("produced_item_id", UUID.class),
                                                    row.getBigDecimal("portion_quantity"),
                                                    row.getString("portion_unit"))));
                });
        var payments = new HashMap<UUID, List<Payment>>();
        jdbc.sql(
                        """
                        SELECT * FROM payment WHERE order_id IN (:ids)
                        ORDER BY order_id, created_at, id
                        """)
                .param("ids", ids)
                .query(row -> {
                    payments.computeIfAbsent(
                                    row.getObject("order_id", UUID.class), key -> new ArrayList<>())
                            .add(
                                    new Payment(
                                            row.getObject("id", UUID.class),
                                            PaymentMethod.valueOf(row.getString("method")),
                                            row.getBigDecimal("amount"),
                                            row.getBigDecimal("received"),
                                            row.getString("reference"),
                                            row.getString("created_by"),
                                            row.getTimestamp("created_at").toInstant()));
                });
        return rows.stream()
                .map(row ->
                        new Order(
                                row.id(),
                                row.number(),
                                row.status(),
                                row.customerId(),
                                row.note(),
                                lines.getOrDefault(row.id(), List.of()),
                                payments.getOrDefault(row.id(), List.of()),
                                row.closedBy(),
                                row.closedAt(),
                                row.cancelReason(),
                                row.audit()))
                .toList();
    }

    /** An order as stored, before its lines and payments are read. */
    private record Row(
            UUID id,
            long number,
            OrderStatus status,
            UUID customerId,
            String note,
            String closedBy,
            Instant closedAt,
            String cancelReason,
            Audit audit) {}

    private static Row row(ResultSet row) throws SQLException {
        var closedAt = row.getTimestamp("closed_at");
        return new Row(
                row.getObject("id", UUID.class),
                row.getLong("number"),
                OrderStatus.valueOf(row.getString("status")),
                row.getObject("customer_id", UUID.class),
                row.getString("note"),
                row.getString("closed_by"),
                closedAt == null ? null : closedAt.toInstant(),
                row.getString("cancel_reason"),
                new Audit(
                        row.getString("created_by"),
                        row.getTimestamp("created_at").toInstant(),
                        null,
                        null));
    }

    private String currentUser() {
        return auditor.getCurrentAuditor().orElse("system");
    }
}
