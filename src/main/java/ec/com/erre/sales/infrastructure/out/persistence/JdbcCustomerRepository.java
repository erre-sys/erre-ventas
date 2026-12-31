package ec.com.erre.sales.infrastructure.out.persistence;

import ec.com.erre.sales.domain.Audit;
import ec.com.erre.sales.domain.Customer;
import ec.com.erre.sales.domain.port.CustomerBalance;
import ec.com.erre.sales.domain.port.CustomerRepository;
import ec.com.erre.sales.domain.port.CustomerSearch;
import ec.com.erre.sales.domain.port.ResultPage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.AuditorAware;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adapter of the customers, in SQL. The balance is the sum of their delivered orders. */
@Repository
class JdbcCustomerRepository implements CustomerRepository {

    private static final String BALANCE =
            "(SELECT COALESCE(SUM(o.total - o.paid), 0) FROM sales_order o"
                    + " WHERE o.customer_id = c.id AND o.status = 'DELIVERED')";

    private static final String SELECT = "SELECT c.*, " + BALANCE + " AS balance";

    private final JdbcClient jdbc;
    private final AuditorAware<String> auditor;
    private final Clock clock;

    JdbcCustomerRepository(JdbcClient jdbc, AuditorAware<String> auditor, Clock clock) {
        this.jdbc = jdbc;
        this.auditor = auditor;
        this.clock = clock;
    }

    @Override
    public ResultPage<CustomerBalance> search(CustomerSearch search) {
        return new SqlSearch()
                .contains("c.search_text", search.text())
                .equal("c.active", search.active())
                .condition(
                        "(" + BALANCE + " > 0) = :withBalance", "withBalance", search.withBalance())
                .page(
                        jdbc,
                        SELECT + " FROM customer c",
                        " FROM customer c",
                        "c.search_text, c.id",
                        search.page(),
                        search.size(),
                        (row, number) -> withBalance(row));
    }

    @Override
    public Optional<CustomerBalance> findById(UUID id) {
        return jdbc.sql(SELECT + " FROM customer c WHERE c.id = :id")
                .param("id", id)
                .query((row, number) -> withBalance(row))
                .optional();
    }

    @Override
    public Map<UUID, String> findNames(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        var names = new HashMap<UUID, String>();
        jdbc.sql("SELECT id, name FROM customer WHERE id IN (:ids)")
                .param("ids", List.copyOf(ids))
                .query(row -> {
                    names.put(row.getObject("id", UUID.class), row.getString("name"));
                });
        return names;
    }

    @Override
    public Customer add(Customer customer) {
        jdbc.sql(
                        """
                        INSERT INTO customer
                            (id, name, search_text, phone, document, note, active,
                             created_by, created_at)
                        VALUES (:id, :name, :searchText, :phone, :document, :note, :active,
                                :who, :now)
                        """)
                .param("id", customer.id())
                .param("name", customer.name())
                .param("searchText", searchText(customer))
                .param("phone", customer.phone())
                .param("document", customer.document())
                .param("note", customer.note())
                .param("active", customer.active())
                .param("who", currentUser())
                .param("now", Timestamp.from(clock.instant()))
                .update();
        return customer;
    }

    @Override
    public Customer update(Customer customer) {
        jdbc.sql(
                        """
                        UPDATE customer SET name = :name, search_text = :searchText,
                            phone = :phone, document = :document, note = :note, active = :active,
                            updated_by = :who, updated_at = :now
                        WHERE id = :id
                        """)
                .param("id", customer.id())
                .param("name", customer.name())
                .param("searchText", searchText(customer))
                .param("phone", customer.phone())
                .param("document", customer.document())
                .param("note", customer.note())
                .param("active", customer.active())
                .param("who", currentUser())
                .param("now", Timestamp.from(clock.instant()))
                .update();
        return customer;
    }

    /** The name, the phone and the document, without accents, so any of them finds it. */
    private static String searchText(Customer customer) {
        var text = new StringBuilder(SqlSearch.searchable(customer.name()));
        if (customer.phone() != null) {
            text.append(' ').append(customer.phone());
        }
        if (customer.document() != null) {
            text.append(' ').append(customer.document());
        }
        return text.toString();
    }

    private static CustomerBalance withBalance(ResultSet row) throws SQLException {
        var updatedAt = row.getTimestamp("updated_at");
        return new CustomerBalance(
                new Customer(
                        row.getObject("id", UUID.class),
                        row.getString("name"),
                        row.getString("phone"),
                        row.getString("document"),
                        row.getString("note"),
                        row.getBoolean("active"),
                        new Audit(
                                row.getString("created_by"),
                                row.getTimestamp("created_at").toInstant(),
                                row.getString("updated_by"),
                                updatedAt == null ? null : updatedAt.toInstant())),
                row.getBigDecimal("balance"));
    }

    private String currentUser() {
        return auditor.getCurrentAuditor().orElse("system");
    }
}
