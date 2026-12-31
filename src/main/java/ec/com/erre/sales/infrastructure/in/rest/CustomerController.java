package ec.com.erre.sales.infrastructure.in.rest;

import ec.com.erre.sales.application.CustomerService;
import ec.com.erre.sales.domain.port.CustomerSearch;
import ec.com.erre.sales.infrastructure.in.rest.SalesRequests.CustomerRequest;
import ec.com.erre.sales.infrastructure.in.rest.SalesResponses.CustomerResponse;
import ec.com.erre.sales.infrastructure.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Customers and what they owe: {@code /customers}, public as {@code /api/v1/ventas/customers}. */
@RestController
@RequestMapping("/customers")
public class CustomerController {

    private static final String CAN_READ = "hasAuthority('" + Permissions.SALES_READ + "')";
    private static final String CAN_EDIT = "hasAuthority('" + Permissions.CUSTOMERS_EDIT + "')";

    private final CustomerService customers;

    public CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping
    @PreAuthorize(CAN_READ)
    public PageResponse<CustomerResponse> list(
            @RequestParam(name = "q", required = false) @Size(max = 80, message = "{q.invalid}")
                    String q,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "withBalance", required = false) Boolean withBalance,
            @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "{page.invalid}")
                    int page,
            @RequestParam(name = "size", defaultValue = "" + ApiPatterns.PAGE_SIZE_DEFAULT)
                    @Min(value = 1, message = "{size.invalid}")
                    @Max(value = ApiPatterns.PAGE_SIZE_MAX, message = "{size.invalid}")
                    int size) {
        return PageResponse.of(
                customers.search(new CustomerSearch(q, active, withBalance, page, size)),
                CustomerResponse::from);
    }

    @GetMapping("/{id}")
    @PreAuthorize(CAN_READ)
    public CustomerResponse get(@PathVariable("id") UUID id) {
        return CustomerResponse.from(customers.get(id));
    }

    @PostMapping
    @PreAuthorize(CAN_EDIT)
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
        var created = customers.create(request.toInput());
        var location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(created.customer().id())
                        .toUri();
        return ResponseEntity.created(location).body(CustomerResponse.from(created));
    }

    @PutMapping("/{id}")
    @PreAuthorize(CAN_EDIT)
    public CustomerResponse update(
            @PathVariable("id") UUID id, @Valid @RequestBody CustomerRequest request) {
        return CustomerResponse.from(customers.update(id, request.toInput()));
    }
}
