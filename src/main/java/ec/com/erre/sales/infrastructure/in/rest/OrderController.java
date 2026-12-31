package ec.com.erre.sales.infrastructure.in.rest;

import ec.com.erre.sales.application.OrderService;
import ec.com.erre.sales.domain.OrderStatus;
import ec.com.erre.sales.domain.port.OrderSearch;
import ec.com.erre.sales.infrastructure.in.rest.SalesRequests.CancelRequest;
import ec.com.erre.sales.infrastructure.in.rest.SalesRequests.OrderRequest;
import ec.com.erre.sales.infrastructure.in.rest.SalesRequests.PaymentRequest;
import ec.com.erre.sales.infrastructure.in.rest.SalesResponses.MenuDishResponse;
import ec.com.erre.sales.infrastructure.in.rest.SalesResponses.OrderResponse;
import ec.com.erre.sales.infrastructure.in.rest.SalesResponses.OrderSummaryResponse;
import ec.com.erre.sales.infrastructure.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * The counter: {@code /menu} and {@code /orders}, public as {@code /api/v1/ventas/...} (the Ingress
 * strips the prefix). The seller takes orders; the cashier also takes the money, delivers and
 * cancels.
 */
@RestController
public class OrderController {

    private static final String CAN_READ = "hasAuthority('" + Permissions.SALES_READ + "')";
    private static final String CAN_TAKE = "hasAuthority('" + Permissions.ORDERS_TAKE + "')";
    private static final String CAN_PAY = "hasAuthority('" + Permissions.PAYMENTS_REGISTER + "')";
    private static final String CAN_DELIVER = "hasAuthority('" + Permissions.ORDERS_DELIVER + "')";
    private static final String CAN_CANCEL = "hasAuthority('" + Permissions.ORDERS_CANCEL + "')";

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/menu")
    @PreAuthorize(CAN_READ)
    public List<MenuDishResponse> menu() {
        return orders.menu().stream().map(MenuDishResponse::from).toList();
    }

    @GetMapping("/orders")
    @PreAuthorize(CAN_READ)
    public PageResponse<OrderSummaryResponse> list(
            @RequestParam(name = "status", required = false) OrderStatus status,
            @RequestParam(name = "customerId", required = false) UUID customerId,
            @RequestParam(name = "withBalance", required = false) Boolean withBalance,
            @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "{page.invalid}")
                    int page,
            @RequestParam(name = "size", defaultValue = "" + ApiPatterns.PAGE_SIZE_DEFAULT)
                    @Min(value = 1, message = "{size.invalid}")
                    @Max(value = ApiPatterns.PAGE_SIZE_MAX, message = "{size.invalid}")
                    int size) {
        return PageResponse.of(
                orders.list(new OrderSearch(status, customerId, withBalance, page, size)),
                OrderSummaryResponse::from);
    }

    @GetMapping("/orders/{id}")
    @PreAuthorize(CAN_READ)
    public OrderResponse get(@PathVariable("id") UUID id) {
        return OrderResponse.from(orders.get(id));
    }

    @PostMapping("/orders")
    @PreAuthorize(CAN_TAKE)
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody OrderRequest request) {
        var created = orders.create(request.toInput());
        var location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(created.order().id())
                        .toUri();
        return ResponseEntity.created(location).body(OrderResponse.from(created));
    }

    @PutMapping("/orders/{id}")
    @PreAuthorize(CAN_TAKE)
    public OrderResponse update(
            @PathVariable("id") UUID id, @Valid @RequestBody OrderRequest request) {
        return OrderResponse.from(orders.update(id, request.toInput()));
    }

    @PostMapping("/orders/{id}/payments")
    @PreAuthorize(CAN_PAY)
    public ResponseEntity<OrderResponse> pay(
            @PathVariable("id") UUID id, @Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(OrderResponse.from(orders.pay(id, request.toInput())));
    }

    @PostMapping("/orders/{id}/deliver")
    @PreAuthorize(CAN_DELIVER)
    public OrderResponse deliver(@PathVariable("id") UUID id) {
        return OrderResponse.from(orders.deliver(id));
    }

    @PostMapping("/orders/{id}/cancel")
    @PreAuthorize(CAN_CANCEL)
    public OrderResponse cancel(
            @PathVariable("id") UUID id, @Valid @RequestBody CancelRequest request) {
        return OrderResponse.from(orders.cancel(id, request.reason().strip()));
    }
}
