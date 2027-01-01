package ec.com.erre.sales.infrastructure.security;

import java.util.Map;
import java.util.Set;

/**
 * Permissions checked by the API, and the realm roles (Keycloak, realm erre) that grant them. The
 * mapping lives in the service, so changing what a role can do is a reviewed code change.
 */
public final class Permissions {

    /** See the menu, the orders and the customers with what they owe. */
    public static final String SALES_READ = "sales:read";

    /** Take orders and change them while open. */
    public static final String ORDERS_TAKE = "orders:take";

    /** Add and change customers. */
    public static final String CUSTOMERS_EDIT = "customers:edit";

    /** Record payments: the money of the counter. */
    public static final String PAYMENTS_REGISTER = "payments:register";

    /** Deliver an order; with something left to pay, it becomes a fiado. */
    public static final String ORDERS_DELIVER = "orders:deliver";

    /** Cancel an open order. */
    public static final String ORDERS_CANCEL = "orders:cancel";

    /** See what a day sold, collected and gave on credit: the money of the counter. */
    public static final String SALES_SUMMARY = "sales:summary";

    /** The seller takes orders; the cashier also handles the money (ADMIN, the same). */
    private static final Set<String> CASHIER =
            Set.of(
                    SALES_READ,
                    ORDERS_TAKE,
                    CUSTOMERS_EDIT,
                    PAYMENTS_REGISTER,
                    ORDERS_DELIVER,
                    ORDERS_CANCEL,
                    SALES_SUMMARY);

    private static final Map<String, Set<String>> BY_ROLE =
            Map.of(
                    "ADMIN", CASHIER,
                    "CAJERO", CASHIER,
                    "VENDEDOR", Set.of(SALES_READ, ORDERS_TAKE, CUSTOMERS_EDIT));

    private Permissions() {}

    /** Permissions granted by a realm role; none for an unknown role. Role names are exact. */
    public static Set<String> grantedBy(String role) {
        return BY_ROLE.getOrDefault(role, Set.of());
    }
}
