package ec.com.erre.sales.domain.port;

import ec.com.erre.sales.domain.Customer;
import java.math.BigDecimal;

/** A customer and what they owe of their delivered orders. */
public record CustomerBalance(Customer customer, BigDecimal balance) {}
