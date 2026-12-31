package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.DishMode;
import ec.com.erre.sales.domain.MenuDish;
import ec.com.erre.sales.domain.port.DishCopyRepository;
import ec.com.erre.sales.domain.port.EventHandler;
import ec.com.erre.sales.domain.port.ReceivedEvent;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The copy of the dishes of erre-catalogo (contract: {@code asyncapi/catalog-events.yaml} of
 * erre-catalogo). Each event carries the whole dish: it replaces the copy, unless the copy already
 * holds a newer one.
 */
@Component
public class MenuCopy implements EventHandler<MenuCopy.DishChanged> {

    private static final Logger log = LoggerFactory.getLogger(MenuCopy.class);

    /** Data of {@code catalog.dish.changed}, version 1. Amounts as text; unknown fields ignored. */
    public record DishChanged(
            UUID dishId,
            String name,
            UUID recipeId,
            String mode,
            UUID producedItemId,
            Portion portion,
            String price,
            int vatRate,
            List<ExtraData> extras,
            boolean active,
            boolean available,
            Integer portionsInStock) {

        public record Portion(String quantity, String unit) {}

        public record ExtraData(
                UUID extraId, String name, String price, UUID recipeId, boolean active) {}
    }

    private final DishCopyRepository dishes;

    public MenuCopy(DishCopyRepository dishes) {
        this.dishes = dishes;
    }

    @Override
    public String type() {
        return "catalog.dish.changed";
    }

    @Override
    public Class<DishChanged> dataType() {
        return DishChanged.class;
    }

    @Override
    public void handle(ReceivedEvent<DishChanged> event) {
        var data = event.data();
        var extras =
                data.extras() == null
                        ? List.<MenuDish.Extra>of()
                        : data.extras().stream()
                                .map(extra ->
                                        new MenuDish.Extra(
                                                extra.extraId(),
                                                extra.name(),
                                                new BigDecimal(extra.price()),
                                                extra.recipeId(),
                                                extra.active()))
                                .toList();
        var copied =
                dishes.save(
                        new MenuDish(
                                data.dishId(),
                                data.name(),
                                data.recipeId(),
                                DishMode.valueOf(data.mode()),
                                data.producedItemId(),
                                new BigDecimal(data.portion().quantity()),
                                data.portion().unit(),
                                new BigDecimal(data.price()),
                                data.vatRate(),
                                extras,
                                data.active(),
                                data.available(),
                                data.portionsInStock(),
                                event.occurredAt()));
        if (!copied) {
            log.info("Copy of dish {} not replaced: it already holds a newer one", data.dishId());
        }
    }
}
