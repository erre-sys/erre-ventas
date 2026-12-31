package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.CustomerNotFoundException;
import ec.com.erre.sales.domain.port.CustomerBalance;
import ec.com.erre.sales.domain.port.CustomerRepository;
import ec.com.erre.sales.domain.port.CustomerSearch;
import ec.com.erre.sales.domain.port.ResultPage;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases of customers. Permissions are checked by the REST adapter. */
@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customers;
    private final Supplier<UUID> ids;

    @Autowired
    public CustomerService(CustomerRepository customers) {
        this(customers, UUID::randomUUID);
    }

    /** With fixed ids, for the tests. */
    CustomerService(CustomerRepository customers, Supplier<UUID> ids) {
        this.customers = customers;
        this.ids = ids;
    }

    public ResultPage<CustomerBalance> search(CustomerSearch search) {
        return customers.search(search);
    }

    public CustomerBalance get(UUID id) {
        return customers.findById(id).orElseThrow(() -> new CustomerNotFoundException(id));
    }

    @Transactional
    public CustomerBalance create(CustomerInput input) {
        var added = customers.add(input.toCustomer(ids.get(), null));
        return get(added.id());
    }

    @Transactional
    public CustomerBalance update(UUID id, CustomerInput input) {
        var current = get(id).customer();
        customers.update(input.toCustomer(id, current.audit()));
        return get(id);
    }
}
