package ec.com.erre.sales.domain.port;

import ec.com.erre.sales.domain.Customer;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** What sales needs to store and read customers. */
public interface CustomerRepository {

    /** By name, then by id. */
    ResultPage<CustomerBalance> search(CustomerSearch search);

    Optional<CustomerBalance> findById(UUID id);

    /** The names of those of the ids that exist. */
    Map<UUID, String> findNames(Collection<UUID> ids);

    Customer add(Customer customer);

    Customer update(Customer customer);
}
