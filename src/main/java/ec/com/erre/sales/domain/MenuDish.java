package ec.com.erre.sales.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A dish of erre-catalogo as the counter sells it, copied from its events.
 *
 * @param price VAT included
 * @param portionsInStock whole portions in inventory for BATCH; null for TO_ORDER
 * @param asOf when the catalog published this state: an older one never replaces it
 */
public record MenuDish(
        UUID dishId,
        String name,
        UUID recipeId,
        DishMode mode,
        UUID producedItemId,
        BigDecimal portionQuantity,
        String portionUnit,
        BigDecimal price,
        int vatRate,
        List<Extra> extras,
        boolean active,
        boolean available,
        Integer portionsInStock,
        Instant asOf) {

    /** An extra of the dish, at its VAT rate. */
    public record Extra(UUID id, String name, BigDecimal price, UUID recipeId, boolean active) {}

    public MenuDish {
        if (dishId == null || name == null || recipeId == null || mode == null || asOf == null) {
            throw new IllegalArgumentException("Dish id, name, recipe, mode and time are required");
        }
        if (price == null || portionQuantity == null || portionUnit == null) {
            throw new IllegalArgumentException("Dish price and portion are required");
        }
        extras = extras == null ? List.of() : List.copyOf(extras);
    }

    public Optional<Extra> activeExtra(UUID extraId) {
        return extras.stream()
                .filter(extra -> extra.active() && extra.id().equals(extraId))
                .findFirst();
    }
}
