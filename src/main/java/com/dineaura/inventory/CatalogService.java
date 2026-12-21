package com.dineaura.inventory;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import static com.dineaura.inventory.StockRules.*;

import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.DefaultMenuItemRepository;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@Service
class CatalogService {
    private final MongoTemplate db;
    private final TenantService tenant;
    private final DefaultMenuItemRepository menu;

    private final ApplicationEventPublisher events;

    CatalogService(MongoTemplate db, TenantService tenant, DefaultMenuItemRepository menu,
                   ApplicationEventPublisher events) {
        this.db = db;
        this.tenant = tenant;
        this.menu = menu;
        this.events = events;
    }

    @Transactional
    public Ingredient convertUnit(String id, String from, String to) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        return StockUnits.convert(db, ingredient(id), name(from), name(to));
    }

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
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Ingredient item = id == null ? new Ingredient() : ingredient(id);
        item.restaurantId = tenant.getCurrentRestaurantId();
        item.name = name(input.name);
        item.key = item.name.toLowerCase(Locale.ROOT);
        Query duplicate = active().addCriteria(where("key").is(item.key).and("id").ne(id));
        check(!db.exists(duplicate, Ingredient.class), "INGREDIENT_DUPLICATE");
        check(input.purchaseFactor != null && input.purchaseFactor.signum() > 0, "INVALID_FIELDS");
        check(input.minStock != null && input.minStock.signum() >= 0, "INVALID_FIELDS");
        StockUnits.guardEdit(db, item, name(input.baseUnit));
        item.baseUnit = name(input.baseUnit);
        item.purchaseUnit = name(input.purchaseUnit);
        item.purchaseFactor = input.purchaseFactor;
        item.minStock = input.minStock;
        try {
            return db.save(item);
        } catch (org.springframework.dao.DuplicateKeyException duplicateKey) {
            throw ApiException.badRequest("INGREDIENT_DUPLICATE", "Tên nguyên liệu đã tồn tại.");
        }
    }

    @Transactional
    public Ingredient removeIngredient(String id) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Ingredient item = ingredient(id);
        Query using = query(where("restaurantId").is(item.restaurantId).and("lines.ingredientId").is(id));
        List<String> dishes = db.find(using, Recipe.class).stream().map(recipe -> recipe.menuItemId).toList();
        check(!db.exists(query(where("id").in(dishes).and("restaurantId").is(item.restaurantId)
                .and("isDeleted").ne(true)), DefaultMenuItem.class), "INGREDIENT_IN_USE");
        for (Balance stock : db.find(query(where("restaurantId").is(item.restaurantId)
                .and("ingredientId").is(id)), Balance.class)) {
            check(stock.quantity.signum() == 0, "INGREDIENT_IN_USE");
        }
        // Only deleted dishes are left here; a portion still waiting to be cooked must not post a deleted ingredient.
        db.updateMulti(using, new Update().pull("lines", query(where("ingredientId").is(id))), Recipe.class);
        item.isDeleted = true;
        item.isActive = false;
        return db.save(item);
    }

    @Transactional
    public Supplier saveSupplier(String id, Supplier input) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Supplier item = id == null ? new Supplier() : supplier(id);
        item.restaurantId = tenant.getCurrentRestaurantId();
        item.name = name(input.name);
        item.phone = input.phone;
        item.address = input.address;
        item.supplierKey = supplierKey(item);
        for (Supplier other : suppliers()) {
            if (!Objects.equals(other.id, id) && supplierKey(other).equals(item.supplierKey)) throw duplicateSupplier();
        }
        try {
            return db.save(item);
        } catch (org.springframework.dao.DuplicateKeyException duplicateKey) {
            throw duplicateSupplier();
        }
    }

    private String supplierKey(Supplier supplier) {
        String phone = Objects.toString(supplier.phone, "").replaceAll("[^0-9]", "");
        return Objects.toString(supplier.name, "").strip().toLowerCase(Locale.ROOT) + ":" + phone;
    }

    private ApiException duplicateSupplier() {
        return ApiException.badRequest("INVALID_FIELDS", "Nhà cung cấp đã có cùng tên và số điện thoại.");
    }

    @Transactional
    public Supplier removeSupplier(String id) {
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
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
        StockWriteGuard.lock(tenant.getCurrentRestaurantId());
        Recipe recipe = recipe(menuId);
        check(input.lines != null, "RECIPE_INVALID");
        if (!input.lines.isEmpty()) validate(input.lines, "RECIPE_INVALID");
        for (Line line : input.lines) {
            check(db.exists(active().addCriteria(where("id").is(line.ingredientId)), Ingredient.class), "RECIPE_INVALID");
        }
        recipe.lines = input.lines;
        Recipe saved = db.save(recipe);
        events.publishEvent(new RecipeChanged(saved));
        return saved;
    }
}

record RecipeChanged(Recipe recipe) {}
