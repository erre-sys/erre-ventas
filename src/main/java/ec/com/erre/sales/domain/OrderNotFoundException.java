package ec.com.erre.sales.domain;

import java.util.UUID;

/** No order has the given id. */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(UUID id) {
        super("Order not found: " + id);
    }
}
