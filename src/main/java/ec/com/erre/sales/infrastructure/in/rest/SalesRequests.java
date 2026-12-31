package ec.com.erre.sales.infrastructure.in.rest;

import ec.com.erre.sales.application.CustomerInput;
import ec.com.erre.sales.application.InvalidFieldException;
import ec.com.erre.sales.application.OrderInput;
import ec.com.erre.sales.application.PaymentInput;
import ec.com.erre.sales.domain.Customer;
import ec.com.erre.sales.domain.Money;
import ec.com.erre.sales.domain.Order;
import ec.com.erre.sales.domain.OrderLine;
import ec.com.erre.sales.domain.Payment;
import ec.com.erre.sales.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * Bodies of the requests (contract: {@code OrderInput}, {@code PaymentInput}, {@code CancelInput},
 * {@code CustomerInput}). Unknown fields are rejected; texts are trimmed.
 */
final class SalesRequests {

    private SalesRequests() {}

    record LineRequest(
            @NotNull(message = "{field.required}") UUID dishId,
            @NotNull(message = "{field.required}")
                    @Min(value = 1, message = "{quantity.invalid}")
                    @Max(value = OrderLine.QUANTITY_MAX, message = "{quantity.invalid}")
                    Integer quantity,
            @Size(max = OrderLine.EXTRAS_MAX, message = "{extraIds.invalid}")
                    List<@NotNull(message = "{extraIds.invalid}") UUID> extraIds) {}

    record OrderRequest(
            UUID customerId,
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{note.invalid}")
                    @Size(max = Order.NOTE_MAX, message = "{note.invalid}")
                    String note,
            @NotNull(message = "{field.required}")
                    @Size(min = 1, max = Order.LINES_MAX, message = "{lines.invalid}")
                    List<@NotNull(message = "{field.required}") @Valid LineRequest> lines) {

        OrderInput toInput() {
            for (int index = 0; index < lines.size(); index++) {
                var extras = lines.get(index).extraIds();
                if (extras != null && new HashSet<>(extras).size() != extras.size()) {
                    throw new InvalidFieldException(
                            "lines[" + index + "].extraIds", "extraIds.invalid");
                }
            }
            return new OrderInput(
                    customerId,
                    strip(note),
                    lines.stream()
                            .map(line ->
                                    new OrderInput.LineInput(
                                            line.dishId(), line.quantity(), line.extraIds()))
                            .toList());
        }
    }

    record PaymentRequest(
            @NotNull(message = "{field.required}") PaymentMethod method,
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.MONEY, message = "{amount.invalid}")
                    String amount,
            @Pattern(regexp = ApiPatterns.MONEY, message = "{amount.invalid}") String received,
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{reference.invalid}")
                    @Size(max = Payment.REFERENCE_MAX, message = "{reference.invalid}")
                    String reference) {

        PaymentInput toInput() {
            var value = new BigDecimal(amount);
            if (!Money.isPositive(value)) {
                throw new InvalidFieldException("amount", "amount.invalid");
            }
            return new PaymentInput(
                    method,
                    value,
                    received == null ? null : new BigDecimal(received),
                    strip(reference));
        }
    }

    record CancelRequest(
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{reason.invalid}")
                    @Size(max = Order.NOTE_MAX, message = "{reason.invalid}")
                    String reason) {}

    record CustomerRequest(
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{customer.name.invalid}")
                    @Size(max = Customer.NAME_MAX, message = "{customer.name.invalid}")
                    String name,
            @Pattern(regexp = Customer.PHONE, message = "{phone.invalid}") String phone,
            @Pattern(regexp = Customer.DOCUMENT, message = "{document.invalid}") String document,
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{note.invalid}")
                    @Size(max = Customer.NOTE_MAX, message = "{note.invalid}")
                    String note,
            @NotNull(message = "{field.required}") Boolean active) {

        CustomerInput toInput() {
            return new CustomerInput(name.strip(), phone, document, strip(note), active);
        }
    }

    static String strip(String text) {
        return text == null ? null : text.strip();
    }
}
