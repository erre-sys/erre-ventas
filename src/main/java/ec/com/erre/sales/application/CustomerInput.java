package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.Audit;
import ec.com.erre.sales.domain.Customer;
import java.util.UUID;

/** What a person provides to add or replace a customer. Texts already trimmed. */
public record CustomerInput(
        String name, String phone, String document, String note, boolean active) {

    Customer toCustomer(UUID id, Audit audit) {
        return new Customer(id, name, phone, document, note, active, audit);
    }
}
