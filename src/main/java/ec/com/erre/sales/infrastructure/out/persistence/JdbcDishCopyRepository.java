package ec.com.erre.sales.infrastructure.out.persistence;

import ec.com.erre.sales.domain.DishMode;
import ec.com.erre.sales.domain.MenuDish;
import ec.com.erre.sales.domain.port.DishCopyRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adapter of the copy of dishes, in SQL: an upsert that only replaces an older row. */
@Repository
class JdbcDishCopyRepository implements DishCopyRepository {

    private final JdbcClient jdbc;

    JdbcDishCopyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<UUID, MenuDish> findByIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        var byId = new HashMap<UUID, MenuDish>();
        withExtras(
                        jdbc.sql("SELECT * FROM dish_copy WHERE id IN (:ids)")
                                .param("ids", List.copyOf(ids))
                                .query((row, number) -> dish(row))
                                .list())
                .forEach(dish -> byId.put(dish.dishId(), dish));
        return byId;
    }

    @Override
    public List<MenuDish> findActive() {
        return withExtras(
                jdbc.sql("SELECT * FROM dish_copy WHERE active ORDER BY search_name, id")
                        .query((row, number) -> dish(row))
                        .list());
    }

    @Override
    public boolean save(MenuDish dish) {
        var replaced =
                jdbc.sql(
                                        """
                                        INSERT INTO dish_copy
                                            (id, name, search_name, recipe_id, mode, produced_item_id,
                                             portion_quantity, portion_unit, price, vat_rate, active,
                                             available, portions_in_stock, as_of)
                                        VALUES (:id, :name, :searchName, :recipeId, :mode, :producedItemId,
                                                :portionQuantity, :portionUnit, :price, :vatRate, :active,
                                                :available, :portionsInStock, :asOf)
                                        ON CONFLICT (id) DO UPDATE SET
                                            name = EXCLUDED.name,
                                            search_name = EXCLUDED.search_name,
                                            recipe_id = EXCLUDED.recipe_id,
                                            mode = EXCLUDED.mode,
                                            produced_item_id = EXCLUDED.produced_item_id,
                                            portion_quantity = EXCLUDED.portion_quantity,
                                            portion_unit = EXCLUDED.portion_unit,
                                            price = EXCLUDED.price,
                                            vat_rate = EXCLUDED.vat_rate,
                                            active = EXCLUDED.active,
                                            available = EXCLUDED.available,
                                            portions_in_stock = EXCLUDED.portions_in_stock,
                                            as_of = EXCLUDED.as_of
                                        WHERE dish_copy.as_of <= EXCLUDED.as_of
                                        """)
                                .param("id", dish.dishId())
                                .param("name", dish.name())
                                .param("searchName", SqlSearch.searchable(dish.name()))
                                .param("recipeId", dish.recipeId())
                                .param("mode", dish.mode().name())
                                .param("producedItemId", dish.producedItemId())
                                .param("portionQuantity", dish.portionQuantity())
                                .param("portionUnit", dish.portionUnit())
                                .param("price", dish.price())
                                .param("vatRate", dish.vatRate())
                                .param("active", dish.active())
                                .param("available", dish.available())
                                .param("portionsInStock", dish.portionsInStock())
                                .param("asOf", Timestamp.from(dish.asOf()))
                                .update()
                        == 1;
        if (replaced) {
            jdbc.sql("DELETE FROM dish_copy_extra WHERE dish_id = :id")
                    .param("id", dish.dishId())
                    .update();
            var extras = dish.extras();
            for (int position = 0; position < extras.size(); position++) {
                var extra = extras.get(position);
                jdbc.sql(
                                """
                                INSERT INTO dish_copy_extra
                                    (dish_id, position, id, name, price, recipe_id, active)
                                VALUES (:dishId, :position, :id, :name, :price, :recipeId, :active)
                                """)
                        .param("dishId", dish.dishId())
                        .param("position", position)
                        .param("id", extra.id())
                        .param("name", extra.name())
                        .param("price", extra.price())
                        .param("recipeId", extra.recipeId())
                        .param("active", extra.active())
                        .update();
            }
        }
        return replaced;
    }

    private List<MenuDish> withExtras(List<MenuDish> dishes) {
        if (dishes.isEmpty()) {
            return dishes;
        }
        var byDish = new HashMap<UUID, List<MenuDish.Extra>>();
        jdbc.sql(
                        """
                        SELECT * FROM dish_copy_extra
                        WHERE dish_id IN (:ids) ORDER BY dish_id, position
                        """)
                .param("ids", dishes.stream().map(MenuDish::dishId).toList())
                .query(row -> {
                    byDish.computeIfAbsent(
                                    row.getObject("dish_id", UUID.class), id -> new ArrayList<>())
                            .add(
                                    new MenuDish.Extra(
                                            row.getObject("id", UUID.class),
                                            row.getString("name"),
                                            row.getBigDecimal("price"),
                                            row.getObject("recipe_id", UUID.class),
                                            row.getBoolean("active")));
                });
        return dishes.stream()
                .map(dish ->
                        new MenuDish(
                                dish.dishId(),
                                dish.name(),
                                dish.recipeId(),
                                dish.mode(),
                                dish.producedItemId(),
                                dish.portionQuantity(),
                                dish.portionUnit(),
                                dish.price(),
                                dish.vatRate(),
                                byDish.getOrDefault(dish.dishId(), List.of()),
                                dish.active(),
                                dish.available(),
                                dish.portionsInStock(),
                                dish.asOf()))
                .toList();
    }

    private static MenuDish dish(ResultSet row) throws SQLException {
        return new MenuDish(
                row.getObject("id", UUID.class),
                row.getString("name"),
                row.getObject("recipe_id", UUID.class),
                DishMode.valueOf(row.getString("mode")),
                row.getObject("produced_item_id", UUID.class),
                row.getBigDecimal("portion_quantity"),
                row.getString("portion_unit"),
                row.getBigDecimal("price"),
                row.getInt("vat_rate"),
                List.of(),
                row.getBoolean("active"),
                row.getBoolean("available"),
                row.getObject("portions_in_stock", Integer.class),
                row.getTimestamp("as_of").toInstant());
    }
}
