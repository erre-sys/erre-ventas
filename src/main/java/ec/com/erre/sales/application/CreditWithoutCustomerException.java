package ec.com.erre.sales.application;

import java.util.UUID;

/** An order delivered with something left to pay is a fiado: it needs a customer. */
public class CreditWithoutCustomerException extends RuntimeException {

    public CreditWithoutCustomerException(UUID orderId) {
        super("Order " + orderId + " has a balance and no customer");
    }
}
