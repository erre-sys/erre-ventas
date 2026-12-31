package ec.com.erre.sales.domain.port;

import ec.com.erre.sales.domain.OrderStatus;
import java.util.UUID;

/** The filters of the list of orders; a null one does not filter. */
public record OrderSearch(
        OrderStatus status, UUID customerId, Boolean withBalance, int page, int size) {}
