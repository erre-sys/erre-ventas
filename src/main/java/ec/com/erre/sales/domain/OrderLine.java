package ec.com.erre.sales.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * One dish of an order, at the price of the catalog when it was taken.
 *
 * @param dish what the catalog said of it then: what inventory takes out on delivery
 * @param unitPrice VAT included
 */
public record OrderLine(
        UUID dishId,
        String name,
        int quantity,
        BigDecimal unitPrice,
        int vatRate,
        List<LineExtra> extras,
        Made dish) {

    public static final int QUANTITY_MAX = 100;
    public static final int EXTRAS_MAX = 10;

    /** An extra chosen for the line, at its price then. */
    public record LineExtra(UUID extraId, String name, BigDecimal price, UUID recipeId) {}

    /** How the dish is made, to take it out of inventory. */
    public record Made(
            UUID recipeId,
            DishMode mode,
            UUID producedItemId,
            BigDecimal portionQuantity,
            String portionUnit) {}

    public OrderLine {
        if (dishId == null || name == null || unitPrice == null || dish == null) {
            throw new IllegalArgumentException("Line dish, name, price and recipe are required");
        }
        if (quantity < 1 || quantity > QUANTITY_MAX) {
            throw new IllegalArgumentException("Line quantity is 1 to " + QUANTITY_MAX);
        }
        extras = extras == null ? List.of() : List.copyOf(extras);
        if (extras.size() > EXTRAS_MAX) {
            throw new IllegalArgumentException("A line has up to " + EXTRAS_MAX + " extras");
        }
    }

    /** (unit price + extras) × quantity. */
    public BigDecimal total() {
        var each = unitPrice;
        for (var extra : extras) {
            each = each.add(extra.price());
        }
        return Money.of(each.multiply(BigDecimal.valueOf(quantity)));
    }

    public BigDecimal base() {
        return Money.base(total(), vatRate);
    }
}
