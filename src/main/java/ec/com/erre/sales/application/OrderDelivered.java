package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.Decimals;
import ec.com.erre.sales.domain.Order;
import java.util.List;
import java.util.UUID;

/**
 * Data of {@value OrderService#ORDER_DELIVERED}, version 1: what the delivered order used, so it is
 * taken out of inventory. A BATCH dish takes out its portions of what its recipe produces; a
 * TO_ORDER one, the ingredients of its recipe. An extra with a recipe, its ingredients too.
 */
public record OrderDelivered(UUID orderId, long number, List<Line> lines) {

    /** One portion, in the base unit (g, ml or unit). */
    public record Portion(String quantity, String unit) {}

    public record LineExtra(UUID extraId, UUID recipeId) {}

    public record Line(
            UUID dishId,
            UUID recipeId,
            String mode,
            UUID producedItemId,
            Portion portion,
            int quantity,
            List<LineExtra> extras) {}

    static OrderDelivered of(Order order) {
        return new OrderDelivered(
                order.id(),
                order.number(),
                order.lines().stream()
                        .map(line ->
                                new Line(
                                        line.dishId(),
                                        line.dish().recipeId(),
                                        line.dish().mode().name(),
                                        line.dish().producedItemId(),
                                        new Portion(
                                                Decimals.plain(line.dish().portionQuantity()),
                                                line.dish().portionUnit()),
                                        line.quantity(),
                                        line.extras().stream()
                                                .map(extra ->
                                                        new LineExtra(
                                                                extra.extraId(), extra.recipeId()))
                                                .toList()))
                        .toList());
    }
}
