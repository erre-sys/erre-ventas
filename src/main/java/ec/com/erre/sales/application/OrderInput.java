package ec.com.erre.sales.application;

import java.util.List;
import java.util.UUID;

/**
 * What a person provides to take or change an order. The prices come from the catalog.
 *
 * @param note already trimmed; null when there is none
 */
public record OrderInput(UUID customerId, String note, List<LineInput> lines) {

    public OrderInput {
        lines = List.copyOf(lines);
    }

    /** One dish, how many, and the extras chosen for it. */
    public record LineInput(UUID dishId, int quantity, List<UUID> extraIds) {

        public LineInput {
            extraIds = extraIds == null ? List.of() : List.copyOf(extraIds);
        }
    }
}
