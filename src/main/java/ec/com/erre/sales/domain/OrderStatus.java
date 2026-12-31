package ec.com.erre.sales.domain;

/** Where an order is. */
public enum OrderStatus {
    /** Being taken and paid. */
    OPEN,
    /** It left: inventory takes out what it used. With something left to pay, it is a fiado. */
    DELIVERED,
    /** It did not go ahead. */
    CANCELLED
}
