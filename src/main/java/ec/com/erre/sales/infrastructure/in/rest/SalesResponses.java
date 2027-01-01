package ec.com.erre.sales.infrastructure.in.rest;

import ec.com.erre.sales.application.OrderView;
import ec.com.erre.sales.domain.DaySummary;
import ec.com.erre.sales.domain.Decimals;
import ec.com.erre.sales.domain.DishMode;
import ec.com.erre.sales.domain.MenuDish;
import ec.com.erre.sales.domain.OrderStatus;
import ec.com.erre.sales.domain.PaymentMethod;
import ec.com.erre.sales.domain.port.CustomerBalance;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** What the API returns (contract: {@code Menu}, {@code Order}, {@code Customer}...). */
final class SalesResponses {

    private SalesResponses() {}

    record CollectedResponse(PaymentMethod method, String amount, int payments) {}

    record DaySummaryResponse(
            LocalDate date,
            String sold,
            int orders,
            String averageTicket,
            String collected,
            List<CollectedResponse> byMethod,
            String credit) {

        static DaySummaryResponse from(DaySummary summary) {
            return new DaySummaryResponse(
                    summary.date(),
                    Decimals.money(summary.sold()),
                    summary.orders(),
                    Decimals.money(summary.averageTicket()),
                    Decimals.money(summary.collectedTotal()),
                    Arrays.stream(PaymentMethod.values())
                            .map(method -> {
                                var collected = summary.collected().get(method);
                                return new CollectedResponse(
                                        method,
                                        Decimals.money(collected.amount()),
                                        collected.payments());
                            })
                            .toList(),
                    Decimals.money(summary.credit()));
        }
    }

    record MenuExtraResponse(UUID id, String name, String price) {}

    record MenuDishResponse(
            UUID dishId,
            String name,
            String price,
            int vatRate,
            DishMode mode,
            boolean available,
            Integer portionsInStock,
            List<MenuExtraResponse> extras) {

        static MenuDishResponse from(MenuDish dish) {
            return new MenuDishResponse(
                    dish.dishId(),
                    dish.name(),
                    Decimals.money(dish.price()),
                    dish.vatRate(),
                    dish.mode(),
                    dish.available(),
                    dish.portionsInStock(),
                    dish.extras().stream()
                            .filter(MenuDish.Extra::active)
                            .map(extra ->
                                    new MenuExtraResponse(
                                            extra.id(),
                                            extra.name(),
                                            Decimals.money(extra.price())))
                            .toList());
        }
    }

    record CustomerRef(UUID id, String name) {}

    record LineExtraResponse(UUID extraId, String name, String price) {}

    record LineResponse(
            UUID dishId,
            String name,
            int quantity,
            String unitPrice,
            int vatRate,
            List<LineExtraResponse> extras,
            String total) {}

    record TotalsResponse(String total, String base, String vat) {}

    record PaymentResponse(
            UUID id,
            PaymentMethod method,
            String amount,
            String received,
            String change,
            String reference,
            String createdBy,
            Instant createdAt) {}

    record OrderResponse(
            UUID id,
            long number,
            OrderStatus status,
            CustomerRef customer,
            String note,
            List<LineResponse> lines,
            TotalsResponse totals,
            List<PaymentResponse> payments,
            String paid,
            String balance,
            String createdBy,
            Instant createdAt,
            String deliveredBy,
            Instant deliveredAt,
            String cancelledBy,
            Instant cancelledAt,
            String cancelReason) {

        static OrderResponse from(OrderView view) {
            var order = view.order();
            boolean delivered = order.status() == OrderStatus.DELIVERED;
            boolean cancelled = order.status() == OrderStatus.CANCELLED;
            return new OrderResponse(
                    order.id(),
                    order.number(),
                    order.status(),
                    order.customerId() == null
                            ? null
                            : new CustomerRef(order.customerId(), view.customerName()),
                    order.note(),
                    order.lines().stream()
                            .map(line ->
                                    new LineResponse(
                                            line.dishId(),
                                            line.name(),
                                            line.quantity(),
                                            Decimals.money(line.unitPrice()),
                                            line.vatRate(),
                                            line.extras().stream()
                                                    .map(extra ->
                                                            new LineExtraResponse(
                                                                    extra.extraId(),
                                                                    extra.name(),
                                                                    Decimals.money(extra.price())))
                                                    .toList(),
                                            Decimals.money(line.total())))
                            .toList(),
                    new TotalsResponse(
                            Decimals.money(order.total()),
                            Decimals.money(order.base()),
                            Decimals.money(order.vat())),
                    order.payments().stream()
                            .map(payment ->
                                    new PaymentResponse(
                                            payment.id(),
                                            payment.method(),
                                            Decimals.money(payment.amount()),
                                            payment.received() == null
                                                    ? null
                                                    : Decimals.money(payment.received()),
                                            payment.change() == null
                                                    ? null
                                                    : Decimals.money(payment.change()),
                                            payment.reference(),
                                            payment.createdBy(),
                                            payment.createdAt()))
                            .toList(),
                    Decimals.money(order.paid()),
                    Decimals.money(order.balance()),
                    order.audit().createdBy(),
                    order.audit().createdAt(),
                    delivered ? order.closedBy() : null,
                    delivered ? order.closedAt() : null,
                    cancelled ? order.closedBy() : null,
                    cancelled ? order.closedAt() : null,
                    order.cancelReason());
        }
    }

    record OrderSummaryResponse(
            UUID id,
            long number,
            OrderStatus status,
            String customerName,
            String total,
            String paid,
            String balance,
            Instant createdAt) {

        static OrderSummaryResponse from(OrderView view) {
            var order = view.order();
            return new OrderSummaryResponse(
                    order.id(),
                    order.number(),
                    order.status(),
                    view.customerName(),
                    Decimals.money(order.total()),
                    Decimals.money(order.paid()),
                    Decimals.money(order.balance()),
                    order.audit().createdAt());
        }
    }

    record CustomerResponse(
            UUID id,
            String name,
            String phone,
            String document,
            String note,
            boolean active,
            String balance,
            String createdBy,
            Instant createdAt) {

        static CustomerResponse from(CustomerBalance found) {
            var customer = found.customer();
            return new CustomerResponse(
                    customer.id(),
                    customer.name(),
                    customer.phone(),
                    customer.document(),
                    customer.note(),
                    customer.active(),
                    Decimals.money(found.balance()),
                    customer.audit().createdBy(),
                    customer.audit().createdAt());
        }
    }
}
