package ec.com.erre.sales.domain.port;

import ec.com.erre.sales.domain.Order;
import ec.com.erre.sales.domain.OrderStatus;
import ec.com.erre.sales.domain.Payment;
import java.util.Optional;
import java.util.UUID;

/** What sales needs to store and read orders. */
public interface OrderRepository {

    /** Newest first. */
    ResultPage<Order> search(OrderSearch search);

    Optional<Order> findById(UUID id);

    /** Locks the order until the end of the transaction: two payments never cross. */
    Optional<Order> lock(UUID id);

    /** Stores a new order and gives it the next number. */
    Order add(Order order);

    /** Replaces the customer, the note and the lines. */
    Order replace(Order order);

    void addPayment(UUID orderId, Payment payment);

    /** Delivers or cancels it, with who and when. */
    void close(UUID orderId, OrderStatus status, String cancelReason);
}
