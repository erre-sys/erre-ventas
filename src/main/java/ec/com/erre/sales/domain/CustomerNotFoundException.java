package ec.com.erre.sales.domain;

import java.util.UUID;

/** No customer has the given id. */
public class CustomerNotFoundException extends RuntimeException {

    public CustomerNotFoundException(UUID id) {
        super("Customer not found: " + id);
    }
}
