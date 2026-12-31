package ec.com.erre.sales.domain;

import java.util.UUID;

/** The order was already delivered or cancelled: it cannot change. */
public class OrderNotOpenException extends RuntimeException {

    public OrderNotOpenException(UUID id) {
        super("Order is not open: " + id);
    }
}
