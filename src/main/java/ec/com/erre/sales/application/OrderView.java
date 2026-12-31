package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.Order;

/** An order with the name of its customer, to show it. */
public record OrderView(Order order, String customerName) {}
