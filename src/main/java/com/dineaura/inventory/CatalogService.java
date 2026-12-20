package com.dineaura.inventory;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static com.dineaura.inventory.StockRules.*;

import com.dineaura.menu.DefaultMenuItemRepository;
import org.springframework.data.mongodb.core.query.Query;

@Service
@RequiredArgsConstructor
class CatalogService {
    private final MongoTemplate db;
    private final TenantService tenant;
    private final DefaultMenuItemRepository menu;

    Query active() {
        return query(where("restaurantId").is(tenant.getCurrentRestaurantId()).and("isDeleted").is(false));
    }

    List<Ingredient> ingredients() {
        return db.find(active(), Ingredient.class);
    }

    record ArchivedIngredient(String id, String name, String baseUnit, String purchaseUnit) {}

    List<ArchivedIngredient> archivedIngredients() {
        Query archived = query(where("restaurantId").is(tenant.getCurrentRestaurantId()).and("isDeleted").is(true));
        archived.fields().include("name", "baseUnit", "purchaseUnit");
        List<ArchivedIngredient> result = new ArrayList<>();
        for (Ingredient item : db.find(archived, Ingredient.class)) {
            result.add(new ArchivedIngredient(item.id, item.name, item.baseUnit, item.purchaseUnit));
        }
        return result;
    }

    Ingredient ingredient(String id) {
        return required(db.findOne(active().addCriteria(where("id").is(id)), Ingredient.class));
    }

    List<Supplier> suppliers() {
        return db.find(active(), Supplier.class);
    }

    Supplier supplier(String id) {
        return required(db.findOne(active().addCriteria(where("id").is(id)), Supplier.class));
    }

    @Transactional
    public Ingredient saveIngredient(String id, Ingredient input) {
        Ingredient item = id == null ? new Ingredient() : ingredient(id);
        item.restaurantId = tenant.getCurrentRestaurantId();
        item.name = name(input.name);
        item.key = item.name.toLowerCase(Locale.ROOT);
        Query duplicate = active().addCriteria(where("key").is(item.key).and("id").ne(id));
        check(!db.exists(duplicate, Ingredient.class), "INGREDIENT_DUPLICATE");
        check(input.purchaseFactor != null && input.purchaseFactor.signum() > 0, "INVALID_FIELDS");
        check(input.minStock != null && input.minStock.signum() >= 0, "INVALID_FIELDS");
        item.baseUnit = name(input.baseUnit);
        item.purchaseUnit = name(input.purchaseUnit);
        item.purchaseFactor = input.purchaseFactor;
        item.minStock = input.minStock;
        return db.save(item);
    }

    @Transactional
    public Ingredient removeIngredient(String id) {
        Ingredient item = ingredient(id);
        var own = where("restaurantId").is(item.restaurantId);
        check(!db.exists(query(own.and("lines.ingredientId").is(id)), Recipe.class), "INGREDIENT_IN_USE");
        for (Balance stock : db.find(query(where("restaurantId").is(item.restaurantId)
                .and("ingredientId").is(id)), Balance.class)) {
            check(stock.quantity.signum() == 0, "INGREDIENT_IN_USE");
        }
        item.isDeleted = true;
        item.isActive = false;
        return db.save(item);
    }

    Supplier saveSupplier(String id, Supplier input) {
        Supplier item = id == null ? new Supplier() : supplier(id);
        item.restaurantId = tenant.getCurrentRestaurantId();
        item.name = name(input.name);
        item.phone = input.phone;
        item.address = input.address;
        return db.save(item);
    }

    Supplier removeSupplier(String id) {
        Supplier item = supplier(id);
        item.isDeleted = true;
        return db.save(item);
    }

    Recipe recipe(String menuId) {
        String restaurant = tenant.getCurrentRestaurantId();
        required(menu.findByIdAndRestaurantIdAndIsDeletedNot(menuId, restaurant, true).orElse(null));
        Recipe recipe = db.findOne(query(where("restaurantId").is(restaurant).and("menuItemId").is(menuId)), Recipe.class);
        if (recipe != null) return recipe;
        recipe = new Recipe();
        recipe.restaurantId = restaurant;
        recipe.id = restaurant + ":" + menuId;
        recipe.menuItemId = menuId;
        recipe.lines = List.of();
        return recipe;
    }

    @Transactional
    public Recipe saveRecipe(String menuId, Recipe input) {
        Recipe recipe = recipe(menuId);
        check(input.lines != null, "RECIPE_INVALID");
        if (!input.lines.isEmpty()) validate(input.lines, "RECIPE_INVALID");
        for (Line line : input.lines) {
            check(db.exists(active().addCriteria(where("id").is(line.ingredientId)), Ingredient.class), "RECIPE_INVALID");
        }
        recipe.lines = input.lines;
        return db.save(recipe);
    }
}
