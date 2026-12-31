package ec.com.erre.sales.domain.port;

import ec.com.erre.sales.domain.MenuDish;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The copy of the dishes of erre-catalogo. */
public interface DishCopyRepository {

    /** Those of the ids that are in the copy. */
    Map<UUID, MenuDish> findByIds(Collection<UUID> ids);

    /** The active ones, by name. */
    List<MenuDish> findActive();

    /**
     * Keeps the dish unless the copy already holds a newer one ({@code asOf}). Returns false when
     * it was older and nothing changed.
     */
    boolean save(MenuDish dish);
}
