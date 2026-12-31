package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.DishMode;
import ec.com.erre.sales.domain.MenuDish;
import ec.com.erre.sales.domain.Order;
import ec.com.erre.sales.domain.OrderLine;
import ec.com.erre.sales.domain.OrderNotFoundException;
import ec.com.erre.sales.domain.OrderNotOpenException;
import ec.com.erre.sales.domain.OrderStatus;
import ec.com.erre.sales.domain.Payment;
import ec.com.erre.sales.domain.PaymentMethod;
import ec.com.erre.sales.domain.port.CustomerRepository;
import ec.com.erre.sales.domain.port.DishCopyRepository;
import ec.com.erre.sales.domain.port.EventPublisher;
import ec.com.erre.sales.domain.port.OrderRepository;
import ec.com.erre.sales.domain.port.OrderSearch;
import ec.com.erre.sales.domain.port.ResultPage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use cases of orders. Permissions are checked by the REST adapter. Delivering one tells inventory
 * what it used ({@value #ORDER_DELIVERED}).
 */
@Service
@Transactional(readOnly = true)
public class OrderService {

    public static final String ORDER_DELIVERED = "sales.order.delivered";

    private final OrderRepository orders;
    private final DishCopyRepository dishes;
    private final CustomerRepository customers;
    private final EventPublisher events;
    private final Supplier<UUID> ids;

    @Autowired
    public OrderService(
            OrderRepository orders,
            DishCopyRepository dishes,
            CustomerRepository customers,
            EventPublisher events) {
        this(orders, dishes, customers, events, UUID::randomUUID);
    }

    /** With fixed ids, for the tests. */
    OrderService(
            OrderRepository orders,
            DishCopyRepository dishes,
            CustomerRepository customers,
            EventPublisher events,
            Supplier<UUID> ids) {
        this.orders = orders;
        this.dishes = dishes;
        this.customers = customers;
        this.events = events;
        this.ids = ids;
    }

    public ResultPage<OrderView> list(OrderSearch search) {
        var found = orders.search(search);
        return new ResultPage<>(
                views(found.content()), found.page(), found.size(), found.totalElements());
    }

    public OrderView get(UUID id) {
        return views(List.of(find(id))).getFirst();
    }

    /** The menu of the counter: the active dishes of the catalog. */
    public List<MenuDish> menu() {
        return dishes.findActive();
    }

    @Transactional
    public OrderView create(OrderInput input) {
        checkCustomer(input.customerId());
        var order =
                new Order(
                        ids.get(),
                        0,
                        OrderStatus.OPEN,
                        input.customerId(),
                        input.note(),
                        priced(input.lines()),
                        List.of(),
                        null,
                        null,
                        null,
                        null);
        return get(orders.add(order).id());
    }

    /** Priced again with the catalog now; the new total may not be less than what was paid. */
    @Transactional
    public OrderView update(UUID id, OrderInput input) {
        var order = open(id);
        checkCustomer(input.customerId());
        var changed =
                new Order(
                        order.id(),
                        order.number(),
                        order.status(),
                        input.customerId(),
                        input.note(),
                        priced(input.lines()),
                        order.payments(),
                        null,
                        null,
                        null,
                        order.audit());
        if (changed.balance().signum() < 0) {
            throw new InvalidFieldException("lines", "order.belowPaid");
        }
        orders.replace(changed);
        return get(id);
    }

    /** While open, or later if it was delivered with something left to pay. */
    @Transactional
    public OrderView pay(UUID id, PaymentInput input) {
        var order = orders.lock(id).orElseThrow(() -> new OrderNotFoundException(id));
        if (order.status() == OrderStatus.CANCELLED
                || (order.status() == OrderStatus.DELIVERED && order.balance().signum() == 0)) {
            throw new OrderNotOpenException(id);
        }
        if (input.amount().compareTo(order.balance()) > 0) {
            throw new InvalidFieldException("amount", "payment.tooMuch");
        }
        if (input.received() != null
                && (input.method() != PaymentMethod.CASH
                        || input.received().compareTo(input.amount()) < 0)) {
            throw new InvalidFieldException("received", "payment.received.invalid");
        }
        orders.addPayment(
                id,
                new Payment(
                        ids.get(),
                        input.method(),
                        input.amount(),
                        input.received(),
                        input.reference(),
                        null,
                        null));
        return get(id);
    }

    /**
     * The portions are checked again, as the stock may have changed since it was taken. With
     * something left to pay it needs a customer: it becomes a fiado.
     */
    @Transactional
    public OrderView deliver(UUID id) {
        var order = open(id);
        checkPortions(order.lines(), dishes.findByIds(dishIds(order.lines())));
        if (order.balance().signum() > 0 && order.customerId() == null) {
            throw new CreditWithoutCustomerException(id);
        }
        orders.close(id, OrderStatus.DELIVERED, null);
        events.publish(ORDER_DELIVERED, 1, OrderDelivered.of(order));
        return get(id);
    }

    /** Only an open order without payments. */
    @Transactional
    public OrderView cancel(UUID id, String reason) {
        var order = open(id);
        if (order.paid().signum() > 0) {
            throw new InvalidFieldException("reason", "order.hasPayments");
        }
        orders.close(id, OrderStatus.CANCELLED, reason);
        return get(id);
    }

    private Order find(UUID id) {
        return orders.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    private Order open(UUID id) {
        var order = orders.lock(id).orElseThrow(() -> new OrderNotFoundException(id));
        if (!order.isOpen()) {
            throw new OrderNotOpenException(id);
        }
        return order;
    }

    private void checkCustomer(UUID customerId) {
        if (customerId != null && customers.findById(customerId).isEmpty()) {
            throw new InvalidFieldException("customerId", "customer.notFound");
        }
    }

    /** Each line at the price of the catalog now; every dish available, every extra active. */
    private List<OrderLine> priced(List<OrderInput.LineInput> inputs) {
        var copies = dishes.findByIds(inputs.stream().map(OrderInput.LineInput::dishId).toList());
        var lines = new ArrayList<OrderLine>();
        for (int index = 0; index < inputs.size(); index++) {
            var input = inputs.get(index);
            var dish = copies.get(input.dishId());
            if (dish == null || !dish.active() || !dish.available()) {
                throw new InvalidFieldException("lines[" + index + "].dishId", "dish.unavailable");
            }
            var extras = new ArrayList<OrderLine.LineExtra>();
            for (var extraId : input.extraIds()) {
                var extra = dish.activeExtra(extraId);
                if (extra.isEmpty()) {
                    throw new InvalidFieldException(
                            "lines[" + index + "].extraIds", "extra.unavailable");
                }
                extras.add(
                        new OrderLine.LineExtra(
                                extraId,
                                extra.get().name(),
                                extra.get().price(),
                                extra.get().recipeId()));
            }
            lines.add(
                    new OrderLine(
                            dish.dishId(),
                            dish.name(),
                            input.quantity(),
                            dish.price(),
                            dish.vatRate(),
                            extras,
                            new OrderLine.Made(
                                    dish.recipeId(),
                                    dish.mode(),
                                    dish.producedItemId(),
                                    dish.portionQuantity(),
                                    dish.portionUnit())));
        }
        checkPortions(lines, copies);
        return lines;
    }

    /** For a BATCH dish, all its lines together may not ask for more portions than there are. */
    private static void checkPortions(List<OrderLine> lines, Map<UUID, MenuDish> copies) {
        var asked = new HashMap<UUID, Integer>();
        for (int index = 0; index < lines.size(); index++) {
            var line = lines.get(index);
            var dish = copies.get(line.dishId());
            if (dish == null || dish.mode() != DishMode.BATCH) {
                continue;
            }
            int total = asked.merge(line.dishId(), line.quantity(), Integer::sum);
            int inStock = dish.portionsInStock() == null ? 0 : dish.portionsInStock();
            if (total > inStock) {
                throw new InvalidFieldException(
                        "lines[" + index + "].quantity", "portions.notEnough");
            }
        }
    }

    private static List<UUID> dishIds(List<OrderLine> lines) {
        return lines.stream().map(OrderLine::dishId).distinct().toList();
    }

    private List<OrderView> views(List<Order> list) {
        var names =
                customers.findNames(
                        list.stream().map(Order::customerId).filter(Objects::nonNull).toList());
        return list.stream()
                .map(order ->
                        new OrderView(
                                order,
                                order.customerId() == null ? null : names.get(order.customerId())))
                .toList();
    }
}
