package ec.com.erre.sales.domain;

/** How a payment was made. Only recorded: there is no payment gateway. */
public enum PaymentMethod {
    CASH,
    TRANSFER,
    CARD
}
