package com.dineaura.inventory;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.menu.DefaultMenuItemRepository;
import com.dineaura.menu.service.BranchMenuItemService;
import com.dineaura.order.OrderItem;
import com.dineaura.security.AuthUser;
import com.dineaura.tasknotif.TaskNotifService;
import com.dineaura.user.Role;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionStatus;

import java.math.BigDecimal;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class InventoryIntegrationTest {
    private static Process server;
    private static String mongoHost;
    private static MongoClient client;
    private static MongoTemplate db;
    private static MongoTransactionManager transactions;
    private final TenantService tenant = mock(TenantService.class);
    private final String restaurant = new ObjectId().toHexString();
    private final AuthUser user = new AuthUser("test", "", "", Role.OWNER, restaurant, null);
    private final Branch branch = new Branch();
    private CatalogService catalog;
    private StockLedger ledger;
    private TicketService tickets;
    private Ingredient item;

    @TempDir(cleanup = org.junit.jupiter.api.io.CleanupMode.NEVER)
    static Path data;

    @BeforeAll
    static void start() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        String host = "127.0.0.1:" + port;
        mongoHost = host;
        server = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(port), "--replSet", "stockTest")
                .redirectErrorStream(true).redirectOutput(data.resolve("mongo.log").toFile()).start();
        client = MongoClients.create("mongodb://" + host + "/?directConnection=true");
        Document member = new Document("_id", 0).append("host", host);
        Document config = new Document("_id", "stockTest").append("members", List.of(member));
        var admin = client.getDatabase("admin");
        admin.runCommand(new Document("replSetInitiate", config));
        for (int i = 0; i < 100; i++) {
            if (admin.runCommand(new Document("hello", 1)).getBoolean("isWritablePrimary")) break;
            Thread.sleep(100);
        }
        db = new MongoTemplate(client, "inventory_test");
        transactions = new MongoTransactionManager(db.getMongoDatabaseFactory());
    }

    @AfterAll
    static void stop() throws Exception {
        if (client != null) client.close();
        if (server != null) server.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
    }

    @BeforeEach
    void setup() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", List.of()));
        branch.setRestaurantId(restaurant);
        db.insert(branch);
        when(tenant.getCurrentRestaurantId()).thenReturn(restaurant);
        when(tenant.getCurrentUserId()).thenReturn("owner-1");
        when(tenant.requireBranchForUser(user, branch.getId())).thenReturn(branch);
        catalog = new CatalogService(db, tenant, mock(DefaultMenuItemRepository.class), mock(ApplicationEventPublisher.class));
        ledger = new StockLedger(db, tenant, mock(AuditLogWriter.class), mock(ApplicationEventPublisher.class));
        tickets = new TicketService(db, ledger, tenant, catalog);
        Ingredient input = new Ingredient();
        input.name = "Bột";
        input.baseUnit = "g";
        input.purchaseUnit = "kg";
        input.purchaseFactor = BigDecimal.valueOf(1000);
        input.minStock = BigDecimal.TEN;
        item = catalog.saveIngredient(null, input);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }

    private Ticket input(int quantity, long price) {
        Line line = new Line();
        line.ingredientId = item.id;
        line.quantity = BigDecimal.valueOf(quantity);
        line.unitPrice = price;
        Ticket ticket = new Ticket();
        ticket.lines = List.of(line);
        return ticket;
    }

    @Test
    void openingImportAndCookingReconcile() {
        String id = branch.getId();
        tickets.opening(id, input(1000, 10));
        Supplier supplier = new Supplier();
        supplier.name = "Supplier";
        Ticket receipt = input(1, 20000);
        receipt.supplierId = catalog.saveSupplier(null, supplier).id;
        String ref = tickets.receipt(id, null, receipt).id;
        TransactionStatus tx = transactions.getTransaction(null);
        tickets.finishReceipt(id, ref, true);
        transactions.commit(tx);
        assertThat(ledger.balance(branch, item.id).avgCost).isEqualTo(15);
        assertThatThrownBy(() -> tickets.finishReceipt(id, ref, true)).isInstanceOf(ApiException.class);
        Recipe recipe = new Recipe();
        recipe.restaurantId = restaurant;
        recipe.menuItemId = "dish";
        recipe.lines = input(100, 0).lines;
        db.insert(recipe);
        OrderItem order = new OrderItem();
        order.setId(new ObjectId().toHexString());
        order.setMenuItemId("dish");
        order.setQuantity(2);
        InventoryService service = new InventoryService(db, ledger, tenant, mock(BranchMenuItemService.class),
                mock(TaskNotifService.class));
        service.consumeFor(branch, order);
        service.consumeFor(branch, order);
        assertThat(service.servings(branch, recipe)).isEqualTo(18);
        BigDecimal sum = BigDecimal.ZERO;
        for (Movement movement : db.findAll(Movement.class)) {
            if (id.equals(movement.branchId)) sum = sum.add(movement.quantity);
        }
        assertThat(sum).isEqualByComparingTo("1800");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo(sum);
    }

    @Test
    void ownerCanRecordOpeningAndReadStockThroughHttp() throws Exception {
        String uri = "mongodb://" + mongoHost + "/inventory_test?replicaSet=stockTest";
        var builder = new org.springframework.boot.builder.SpringApplicationBuilder(com.dineaura.DineauraApplication.class);
        try (var context = builder.run("--server.address=127.0.0.1", "--server.port=0",
                "--app.jwt.secret=" + java.util.UUID.randomUUID() + java.util.UUID.randomUUID(),
                "--spring.data.mongodb.uri=" + uri)) {
            var web = (org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext) context;
            var owner = new com.dineaura.user.User();
            owner.setRole(Role.OWNER);
            owner.setEmail(restaurant + "@example.test");
            owner.setName("Owner");
            owner.setRestaurantId(restaurant);
            db.insert(owner);
            var store = new com.dineaura.restaurant.Restaurant();
            store.setId(restaurant);
            store.setOwnerId(owner.getId());
            store.setName("Test");
            store.setSubscriptionExpireTime(java.time.Instant.now().plusSeconds(3600));
            store.setSubscriptionId(new ObjectId().toHexString());
            db.insert(store);
            String token = context.getBean(com.dineaura.security.JwtService.class).accessToken(owner);
            String url = "http://127.0.0.1:" + web.getWebServer().getPort() + "/api/branches/" + branch.getId() + "/stocks";
            String json = """
                    {"lines":[{"ingredientId":"%s","quantity":5,"unitPrice":12}]}
                    """.formatted(item.id);
            var http = java.net.http.HttpClient.newHttpClient();
            var post = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url + "/opening"))
                    .header("Content-Type", "application/json").header("Authorization", "Bearer " + token)
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json)).build();
            var response = http.send(post, java.net.http.HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            var get = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                    .header("Authorization", "Bearer " + token).GET().build();
            var stocks = http.send(get, java.net.http.HttpResponse.BodyHandlers.ofString());
            assertThat(stocks.body()).contains("\"quantity\":5", "\"avgCost\":12");
            checkKitchen(context, AuthUser.of(owner));
        }
    }

    private void checkKitchen(org.springframework.context.ApplicationContext context, AuthUser actor) {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actor, "", List.of()));
        String id = branch.getId();
        var dish = new com.dineaura.menu.DefaultMenuItem();
        dish.setName("Bánh");
        dish.setBasePrice(65000d);
        dish.setRestaurantId(restaurant);
        db.insert(dish);
        var assigned = new com.dineaura.menu.BranchMenuItem();
        assigned.setBranchId(id);
        assigned.setRestaurantId(restaurant);
        assigned.setDefaultMenuItemId(dish.getId());
        db.insert(assigned);
        var menu = context.getBean(com.dineaura.menu.service.MenuAvailabilityService.class);
        var catalogService = context.getBean(CatalogService.class);
        Recipe recipe = new Recipe();
        recipe.lines = input(5, 0).lines;
        catalogService.saveRecipe(dish.getId(), recipe);
        var order = new com.dineaura.order.Order();
        order.setBranchId(id);
        order.setRestaurantId(restaurant);
        order.setTableId(new ObjectId().toHexString());
        db.insert(order);
        var portion = new OrderItem();
        portion.setOrderId(order.getId());
        portion.setStatus("confirmed");
        portion.setMenuItemId(dish.getId());
        portion.setQuantity(1);
        portion.setNameSnapshot(dish.getName());
        db.insert(portion);
        context.getBean(com.dineaura.order.OrderService.class).moveStatus(actor, id, portion.getId(), "cooking");
        assertThat(ledger.balance(branch, item.id).quantity).isZero();
        var alerts = org.springframework.data.mongodb.core.query.Criteria.where("branchId").is(id);
        assertThat(db.count(org.springframework.data.mongodb.core.query.Query.query(alerts),
                com.dineaura.tasknotif.TaskNotif.class)).isEqualTo(1);
        assertThat(menu.soldOutToday(id)).contains(dish.getId());
        var service = context.getBean(TicketService.class);
        Supplier vendor = new Supplier();
        vendor.name = "Test";
        Ticket delivery = input(1, 12000);
        delivery.supplierId = catalogService.saveSupplier(null, vendor).id;
        service.finishReceipt(id, service.receipt(id, null, delivery).id, true);
        assertThat(menu.soldOutToday(id)).doesNotContain(dish.getId());
        var reports = context.getBean(StockReports.class);
        var day = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var report = reports.report(id, day, day).get(item.id);
        assertThat(report.get("end")).isEqualByComparingTo("1000");
        assertThat(report.get("CONSUME")).isEqualByComparingTo("-5");
        var cost = reports.costs(id).get(0);
        assertThat(cost.cost()).isEqualTo(60);
        assertThat(cost.margin()).isEqualTo(64940d);
        assertThatThrownBy(() -> reports.report(id, day, day.minusDays(1))).isInstanceOf(ApiException.class);
        context.getBean(BranchMenuItemService.class).updateSoldOut(id, dish.getId(), true);
        service.finishReceipt(id, service.receipt(id, null, delivery).id, true);
        assertThat(menu.soldOutToday(id)).contains(dish.getId());
    }

    @Test
    void rollbackRemovesBothBalanceAndLedger() {
        TransactionStatus tx = transactions.getTransaction(null);
        tickets.opening(branch.getId(), input(100, 10));
        transactions.rollback(tx);
        assertThat(ledger.balance(branch, item.id).quantity).isZero();
        assertThat(db.findAll(Movement.class)).extracting("branchId").doesNotContain(branch.getId());
    }

    @Test
    void countingPreservesConcurrentSalesAndNeedsApproval() {
        String id = branch.getId();
        tickets.opening(id, input(100, 10));
        String ref = tickets.start(id).id;
        Ticket count = input(80, 0);
        count.reason = "Kiểm kê";
        tickets.count(id, ref, count);
        Ticket waste = input(5, 0);
        waste.reason = "Hỏng";
        tickets.waste(id, waste);
        assertThat(tickets.submit(id, ref, false).status).isEqualTo("PENDING_APPROVAL");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("95");
        tickets.submit(id, ref, true);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("75");
    }

    @Test
    void rejectsInvalidOrDuplicateData() {
        assertThatThrownBy(() -> catalog.saveIngredient(null, item)).isInstanceOf(ApiException.class);
        tickets.opening(branch.getId(), input(2, 10));
        assertThatThrownBy(() -> tickets.opening(branch.getId(), input(1, 10))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> catalog.removeIngredient(item.id)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tickets.waste(branch.getId(), input(1, 0))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tickets.opening(branch.getId(), input(0, 0))).isInstanceOf(ApiException.class);
    }

    private static void fails(String code, int status, org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo(code);
            assertThat(e.getStatus().value()).isEqualTo(status);
        });
    }

    private Ingredient ingredient(String name, String factor, String minStock) {
        Ingredient input = new Ingredient();
        input.name = name;
        input.baseUnit = "g";
        input.purchaseUnit = "kg";
        input.purchaseFactor = new BigDecimal(factor);
        input.minStock = new BigDecimal(minStock);
        return input;
    }

    private String supplier() {
        Supplier supplier = new Supplier();
        supplier.name = "Supplier";
        return catalog.saveSupplier(null, supplier).id;
    }

    private Recipe recipe(String menuId, int quantity) {
        Recipe recipe = new Recipe();
        recipe.id = restaurant + ":" + menuId;
        recipe.restaurantId = restaurant;
        recipe.menuItemId = menuId;
        recipe.lines = input(quantity, 0).lines;
        return db.save(recipe);
    }

    private DefaultMenuItem dish(boolean deleted) {
        DefaultMenuItem dish = new DefaultMenuItem();
        dish.setRestaurantId(restaurant);
        dish.setName("Món");
        dish.setIsActive(false);
        dish.setIsDeleted(deleted);
        return db.save(dish);
    }

    private OrderItem portion(String menuId, int quantity) {
        OrderItem order = new OrderItem();
        order.setId(new ObjectId().toHexString());
        order.setMenuItemId(menuId);
        order.setQuantity(quantity);
        return order;
    }

    /** BR5-2, BR5-3, BR5-4, BR5-5 va bang ma loi SPEC 5.6. */
    @Test
    void setupRulesReturnTheDocumentedErrorCodes() {
        fails("INGREDIENT_DUPLICATE", 400, () -> catalog.saveIngredient(null, ingredient(" BỘT ", "1", "0")));
        fails("INVALID_FIELDS", 400, () -> catalog.saveIngredient(null, ingredient("Muối", "0", "0")));
        fails("INVALID_FIELDS", 400, () -> catalog.saveIngredient(null, ingredient("Muối", "1", "-1")));

        DefaultMenuItemRepository menu = mock(DefaultMenuItemRepository.class);
        when(menu.findByIdAndRestaurantIdAndIsDeletedNot("dish", restaurant, true))
                .thenReturn(java.util.Optional.of(new com.dineaura.menu.DefaultMenuItem()));
        CatalogService recipes = new CatalogService(db, tenant, menu, mock(ApplicationEventPublisher.class));
        Recipe repeated = new Recipe();
        repeated.lines = List.of(input(1, 0).lines.get(0), input(2, 0).lines.get(0));
        fails("RECIPE_INVALID", 400, () -> recipes.saveRecipe("dish", repeated));
        Recipe zero = new Recipe();
        zero.lines = input(0, 0).lines;
        fails("RECIPE_INVALID", 400, () -> recipes.saveRecipe("dish", zero));
        Recipe foreign = new Recipe();
        foreign.lines = input(1, 0).lines;
        foreign.lines.get(0).ingredientId = new ObjectId().toHexString();
        fails("RECIPE_INVALID", 400, () -> recipes.saveRecipe("dish", foreign));

        Recipe used = recipe(dish(false).getId(), 1);
        fails("INGREDIENT_IN_USE", 400, () -> catalog.removeIngredient(item.id));
        db.remove(used);
        tickets.opening(branch.getId(), input(2, 10));
        fails("INGREDIENT_IN_USE", 400, () -> catalog.removeIngredient(item.id));
        fails("OPENING_ALREADY_SET", 400, () -> tickets.opening(branch.getId(), input(1, 10)));
    }

    /** BR5-4, AC5-20. */
    @Test
    void deletedDishDoesNotLockItsIngredients() {
        Ingredient kept = catalog.saveIngredient(null, ingredient("Muối", "1", "0"));
        String hidden = dish(false).getId();
        recipe(hidden, 1);
        String deleted = dish(true).getId();
        Recipe old = recipe(deleted, 5);
        Line salt = new Line();
        salt.ingredientId = kept.id;
        salt.quantity = BigDecimal.valueOf(2);
        old.lines = List.of(old.lines.get(0), salt);
        db.save(old);

        fails("INGREDIENT_IN_USE", 400, () -> catalog.removeIngredient(item.id));
        assertThat(db.findById(old.id, Recipe.class).lines).hasSize(2);

        db.remove(db.findById(restaurant + ":" + hidden, Recipe.class));
        assertThat(catalog.removeIngredient(item.id).isDeleted).isTrue();
        InventoryService service = new InventoryService(db, ledger, tenant, mock(BranchMenuItemService.class),
                mock(TaskNotifService.class));
        service.consumeFor(branch, portion(deleted, 3));
        assertThat(ledger.balance(branch, kept.id).quantity).isEqualByComparingTo("-6");
    }

    /** BR5-13: mon da xoa dung chung nguyen lieu khong duoc chan viec bao het mon dang ban. */
    @Test
    void deletedDishDoesNotStopSoldOutUpdatesOfOthers() {
        String deleted = dish(true).getId();
        String live = dish(false).getId();
        recipe(deleted, 5);
        recipe(live, 5);
        BranchMenuItemService menu = mock(BranchMenuItemService.class);
        doThrow(ApiException.notFound("MENU_ITEM_NOT_FOUND", "")).when(menu)
                .updateInventoryStatus(any(), eq(deleted), anyBoolean());

        new InventoryService(db, ledger, tenant, menu, mock(TaskNotifService.class))
                .changed(new StockChange(ledger.balance(branch, item.id), "Bột", false));

        verify(menu).updateInventoryStatus(branch.getId(), live, true);
        verify(menu, never()).updateInventoryStatus(any(), eq(deleted), anyBoolean());
    }

    /** BR5-7, BR5-8. */
    @Test
    void receiptIsFrozenOnceConfirmedAndRejectsBadLines() {
        String id = branch.getId();
        String supplier = supplier();
        Ticket input = input(1, 20000);
        input.supplierId = supplier;
        for (Ticket bad : List.of(input(0, 10), input(-1, 10), input(1, -1))) {
            bad.supplierId = supplier;
            fails("INVALID_FIELDS", 400, () -> tickets.receipt(id, null, bad));
        }
        String ref = tickets.receipt(id, null, input).id;
        tickets.finishReceipt(id, ref, true);
        fails("RECEIPT_ALREADY_CONFIRMED", 400, () -> tickets.receipt(id, ref, input));
        fails("RECEIPT_ALREADY_CONFIRMED", 400, () -> tickets.finishReceipt(id, ref, true));
        fails("RECEIPT_ALREADY_CONFIRMED", 400, () -> tickets.finishReceipt(id, ref, false));
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("1000");
    }

    /** BR5-11, BR5-12, BR5-15. */
    @Test
    void cookingAllowsNegativeStockSkipsDishesWithoutRecipeAndUsesTheNewRecipeOnlyLater() {
        tickets.opening(branch.getId(), input(100, 10));
        InventoryService service = new InventoryService(db, ledger, tenant, mock(BranchMenuItemService.class),
                mock(TaskNotifService.class));
        service.consumeFor(branch, portion("no-recipe", 3));
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("100");

        String dish = new ObjectId().toHexString();
        recipe(dish, 80);
        service.consumeFor(branch, portion(dish, 1));
        recipe(dish, 30);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("20");
        service.consumeFor(branch, portion(dish, 1));
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("-10");
    }

    private com.dineaura.order.Order openOrder(String dish, int quantity, String status) {
        var order = new com.dineaura.order.Order();
        order.setRestaurantId(restaurant);
        order.setBranchId(branch.getId());
        order.setTableId(new ObjectId().toHexString());
        db.insert(order);
        OrderItem portion = portion(dish, quantity);
        portion.setOrderId(order.getId());
        portion.setStatus(status);
        portion.setNameSnapshot("Phở bò");
        db.insert(portion);
        return order;
    }

    /** BR5-38 (AC5-18): khach khong dat qua so phan con lai sau khi tru phan cac ban dang cho duyet. */
    @Test
    void guestsCannotOrderMorePortionsThanStockLeftAfterPendingOrders() {
        tickets.opening(branch.getId(), input(100, 10));
        InventoryService service = new InventoryService(db, ledger, tenant, mock(BranchMenuItemService.class),
                mock(TaskNotifService.class));
        String pho = new ObjectId().toHexString();
        String steak = new ObjectId().toHexString();
        recipe(pho, 5);
        recipe(steak, 10);
        assertThat(service.portionsLeft(restaurant, branch.getId())).containsEntry(pho, 20).containsEntry(steak, 10);

        openOrder(pho, 15, "pending");
        var paid = openOrder(pho, 50, "pending");
        paid.setIsPaid(true);
        db.save(paid);
        openOrder(pho, 50, "cancelled");
        assertThat(service.portionsLeft(restaurant, branch.getId())).containsEntry(pho, 5).containsEntry(steak, 2);
        var names = java.util.Map.of(pho, "Phở bò", steak, "Bít tết");
        assertThatThrownBy(() -> service.requireStock(restaurant, branch.getId(), java.util.Map.of(pho, 6), true, names))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo("MENU_ITEM_INSUFFICIENT_STOCK");
                    assertThat(e.getMessage()).contains("Phở bò").contains("5 phần");
                });
        service.requireStock(restaurant, branch.getId(), java.util.Map.of(pho, 5), true, names);
        // Hai mon dung chung nguyen lieu: kiem tra tong (3 x 5 + 1 x 10 = 25 vua du, 4 x 5 + 10 thi thieu).
        service.requireStock(restaurant, branch.getId(), java.util.Map.of(pho, 3, steak, 1), true, names);
        assertThatThrownBy(() -> service.requireStock(restaurant, branch.getId(),
                java.util.Map.of(pho, 4, steak, 1), true, names)).isInstanceOf(ApiException.class);
        // Mon chua co dinh luong khong bi gioi han (BR5-11).
        service.requireStock(restaurant, branch.getId(), java.util.Map.of("no-recipe", 99), true, names);
        // Nhan vien duyet: khong tru phan cho duyet, chi so voi ton (BR5-39).
        service.requireStock(restaurant, branch.getId(), java.util.Map.of(pho, 20), false, names);
        assertThatThrownBy(() -> service.requireStock(restaurant, branch.getId(), java.util.Map.of(pho, 21), false, names))
                .isInstanceOf(ApiException.class);
    }

    /** BR5-38: dat, sua, huy mon co dinh luong thi bao chi nhanh tai lai thuc don; mon khong dinh luong thi im lang. */
    @Test
    void portionChangesAnnounceAMenuRefreshOnlyForDishesWithARecipe() {
        InventoryService service = new InventoryService(db, ledger, tenant, mock(BranchMenuItemService.class),
                mock(TaskNotifService.class));
        var realtime = mock(com.dineaura.menu.service.MenuRealtimePublisher.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "realtime", realtime);
        var dish = new com.dineaura.menu.DefaultMenuItem();
        dish.setId(new ObjectId().toHexString());
        dish.setName("Phở bò");
        db.save(dish);

        service.notifyPortionsChanged(restaurant, branch.getId(), List.of(dish.getId()));
        verifyNoInteractions(realtime);

        recipe(dish.getId(), 80);
        service.notifyPortionsChanged(restaurant, branch.getId(), List.of("no-recipe", dish.getId()));
        verify(realtime).publishMenuStatusChange(eq(restaurant), eq(branch.getId()),
                argThat(d -> dish.getId().equals(d.getId())), isNull(), isNull());
    }

    /** BR5-9, BR5-40, INV5-2 (AC5-19): duyet tru kho mot lan; giam hoac huy truoc khi nau thi cong tra dung phan bo. */
    @Test
    void confirmDeductsStockOnceRejectsShortageAndCancelReturnsIt() {
        tickets.opening(branch.getId(), input(160, 10));
        InventoryService service = new InventoryService(db, ledger, tenant, mock(BranchMenuItemService.class),
                mock(TaskNotifService.class));
        String pho = new ObjectId().toHexString();
        recipe(pho, 80);
        OrderItem portion = portion(pho, 2);
        portion.setStatus("confirmed");
        portion.setNameSnapshot("Phở bò");
        db.insert(portion);

        service.syncStock(branch, portion);
        service.syncStock(branch, portion);
        assertThat(ledger.balance(branch, item.id).quantity).isZero();
        assertThatThrownBy(() -> service.requireStock(restaurant, branch.getId(), java.util.Map.of(pho, 1), false,
                java.util.Map.of())).isInstanceOf(ApiException.class);

        // Doi dinh luong sau khi duyet khong lam lech phan cong tra (BR5-15): mon giu dinh luong da chup.
        portion.setStockPlan(java.util.Map.of(item.id, BigDecimal.valueOf(80)));
        recipe(pho, 30);
        portion.setQuantity(1);
        service.syncStock(branch, portion);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("80");
        portion.setStatus("cancelled");
        db.save(portion);
        service.syncStock(branch, portion);
        service.syncStock(branch, portion);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("160");
        assertThat(db.findAll(Movement.class).stream().filter(m -> portion.getId().equals(m.refId))
                .map(m -> m.type).toList()).containsExactlyInAnyOrder("CONSUME", "RETURN", "RETURN");
        var reports = new StockReports(db, catalog, ledger, tenant, service,
                mock(com.dineaura.menu.DefaultMenuItemRepository.class), mock(com.dineaura.menu.BranchMenuItemRepository.class),
                mock(com.dineaura.menu.service.MenuAvailabilityService.class));
        var day = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var report = reports.report(branch.getId(), day, day).get(item.id);
        assertThat(report.get("WASTE")).isEqualByComparingTo("0");
        assertThat(report.get("end")).isEqualByComparingTo("160");
    }

    /** BR5-16 (AC5-5), BR5-17, BR5-23. */
    @Test
    void lowStockAlertsOncePerDropAndEveryWriteIsAudited() {
        List<Object> changes = new java.util.ArrayList<>();
        AuditLogWriter audit = mock(AuditLogWriter.class);
        StockLedger watched = new StockLedger(db, tenant, audit, changes::add);
        TicketService service = new TicketService(db, watched, tenant, catalog);
        String id = branch.getId();
        service.opening(id, input(15, 10));
        for (int i = 0; i < 2; i++) {
            Ticket waste = input(3, 0);
            waste.reason = "Hỏng";
            service.waste(id, waste);
        }
        assertThat(alerts(changes)).isEqualTo(1);
        Ticket refill = input(1, 10000);
        refill.supplierId = supplier();
        service.finishReceipt(id, service.receipt(id, null, refill).id, true);
        Ticket drop = input(1005, 0);
        drop.reason = "Hỏng";
        service.waste(id, drop);
        assertThat(alerts(changes)).isEqualTo(2);

        fails("INVALID_FIELDS", 400, () -> service.waste(id, input(1, 0)));
        Ticket zero = input(0, 0);
        zero.reason = "Hỏng";
        fails("INVALID_FIELDS", 400, () -> service.waste(id, zero));
        verify(audit, times(1)).record(any(), eq(branch), eq("inventory"), eq("IMPORT"), any(), any(), any(), any(),
                eq(java.util.Map.of("quantity", new BigDecimal("9"))), any());
        verify(audit, times(3)).record(any(), eq(branch), eq("inventory"), eq("WASTE"), any(), any(), any(), any(),
                any(), any());
    }

    private static long alerts(List<Object> changes) {
        return changes.stream().filter(change -> ((StockChange) change).alert()).count();
    }

    /** BR5-19, BR5-20 (AC5-6): dung 5% thi ghi ngay, qua 5% moi cho duyet. */
    @Test
    void countWithinFivePercentIsConfirmedWithoutApproval() {
        String id = branch.getId();
        tickets.opening(id, input(100, 10));
        assertThat(count(id, 95).status).isEqualTo("CONFIRMED");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("95");
        Ticket pending = count(id, 90);
        assertThat(pending.status).isEqualTo("PENDING_APPROVAL");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("95");
        fails("COUNT_CLOSED", 400, () -> tickets.submit(id, pending.id, false));
        assertThat(tickets.submit(id, pending.id, true).approvedBy).isEqualTo(tenant.getCurrentUserId());
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("90");
        fails("COUNT_CLOSED", 400, () -> tickets.submit(id, pending.id, true));
    }

    @Test
    void archivedNamesAreScopedAndExcludedFromActiveCatalog() {
        Ingredient removed = catalog.saveIngredient(null, ingredient("Gừng", "1000", "0"));
        catalog.removeIngredient(removed.id);
        assertThat(catalog.archivedIngredients()).containsExactly(
                new CatalogService.ArchivedIngredient(removed.id, removed.name, removed.baseUnit, removed.purchaseUnit));
        assertThat(catalog.ingredients()).extracting(row -> row.id).contains(item.id).doesNotContain(removed.id);
        when(tenant.getCurrentRestaurantId()).thenReturn(new ObjectId().toHexString());
        assertThat(catalog.archivedIngredients()).isEmpty();
    }

    @Test
    void cancelCountOnlyHidesDraftWithoutPostingStock() {
        String id = branch.getId();
        tickets.opening(id, input(100, 10));
        Ticket draft = tickets.start(id);
        fails("COUNT_ALREADY_OPEN", 409, () -> tickets.start(id));
        assertThat(tickets.cancelCount(id, draft.id).status).isEqualTo("CANCELLED");
        Ticket other = count(id, 100);
        Ticket confirmed = count(id, 100);
        Ticket pending = count(id, 50);
        int before = db.findAll(Movement.class).size();
        fails("COUNT_CLOSED", 400, () -> tickets.cancelCount(id, pending.id));
        fails("COUNT_CLOSED", 400, () -> tickets.cancelCount(id, confirmed.id));
        fails("COUNT_ALREADY_OPEN", 409, () -> tickets.start(id));
        assertThat(db.findById(draft.id, Ticket.class, TicketService.COUNTS).status).isEqualTo("CANCELLED");
        assertThat(tickets.list(id, TicketService.COUNTS)).extracting(t -> t.id)
                .contains(other.id, pending.id, confirmed.id).doesNotContain(draft.id);
        fails("COUNT_CLOSED", 400, () -> tickets.cancelCount(id, draft.id));
        fails("COUNT_CLOSED", 400, () -> tickets.count(id, draft.id, input(10, 0)));
        fails("COUNT_CLOSED", 400, () -> tickets.submit(id, draft.id, false));
        assertThat(db.findAll(Movement.class)).hasSize(before);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("100");
        when(tenant.requireBranchForUser(user, id)).thenThrow(ApiException.forbidden("Denied"));
        fails("BRANCH_NOT_FOUND", 404, () -> tickets.cancelCount(id, other.id));
    }

    private Ticket count(String id, int quantity) {
        String ref = tickets.start(id).id;
        Ticket count = input(quantity, 0);
        count.reason = "Kiểm kê";
        tickets.count(id, ref, count);
        return tickets.submit(id, ref, false);
    }

    /** BR5-21, BR5-22. */
    @Test
    void cancelledTransferReturnsEverythingAndForeignTargetIsNotFound() {
        Branch target = new Branch();
        target.setRestaurantId(restaurant);
        db.insert(target);
        Branch foreign = new Branch();
        foreign.setRestaurantId(new ObjectId().toHexString());
        db.insert(foreign);
        tickets.opening(branch.getId(), input(100, 10));
        Ticket outside = input(40, 0);
        outside.toBranchId = foreign.getId();
        fails("STOCK_NOT_FOUND", 404, () -> tickets.transfer(branch.getId(), outside));

        Ticket transfer = input(40, 0);
        transfer.toBranchId = target.getId();
        String ref = tickets.transfer(branch.getId(), transfer).id;
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("60");
        assertThat(tickets.receive(ref, null, true).status).isEqualTo("CANCELLED");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("100");
        fails("TRANSFER_NOT_IN_TRANSIT", 400, () -> tickets.receive(ref, null, true));
    }

    @Test
    void hidesOtherRestaurants() {
        when(tenant.getCurrentRestaurantId()).thenReturn(new ObjectId().toHexString());
        assertThat(catalog.ingredients()).isEmpty();
        assertThatThrownBy(() -> catalog.ingredient(item.id)).isInstanceOf(ApiException.class);
        when(tenant.requireBranchForUser(user, branch.getId())).thenThrow(ApiException.forbidden("Denied"));
        assertThatExceptionOfType(ApiException.class).isThrownBy(() -> ledger.branch(branch.getId()))
                .extracting(ApiException::getStatus).isEqualTo(org.springframework.http.HttpStatus.NOT_FOUND);
    }

    @Test
    void transferChecksCurrentBalanceAndAllowsExactlyWhatRemains() {
        Branch target = new Branch();
        target.setRestaurantId(restaurant);
        db.insert(target);
        String id = branch.getId();
        tickets.opening(id, input(10, 1));
        Ticket request = input(10, 0);
        request.toBranchId = target.getId();
        Ticket waste = input(1, 0);
        waste.reason = "Hỏng";
        tickets.waste(id, waste);
        assertThatThrownBy(() -> tickets.transfer(id, request))
                .isInstanceOf(ApiException.class).hasMessageContaining("không đủ để chuyển");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("9");
        assertThat(tickets.list(id, TicketService.TRANSFERS)).isEmpty();
        request.lines.get(0).quantity = BigDecimal.valueOf(9);
        tickets.transfer(id, request);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("0");
        assertThatThrownBy(() -> tickets.transfer(id, request)).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsNegativeInventoryInputs() {
        String id = branch.getId();
        assertThatThrownBy(() -> tickets.opening(id, input(-1, 1))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tickets.opening(id, input(1, -1))).isInstanceOf(ApiException.class);
        tickets.opening(id, input(10, 1));
        String ref = tickets.start(id).id;
        Ticket count = input(-1, 0);
        count.reason = "Kiểm kê";
        assertThatThrownBy(() -> tickets.count(id, ref, count)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tickets.waste(id, count)).isInstanceOf(ApiException.class);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("10");
    }

    @Test
    void transferDoesNotDeductShortageTwice() {
        Branch target = new Branch();
        target.setRestaurantId(restaurant);
        db.insert(target);
        when(tenant.requireBranchForUser(user, target.getId())).thenReturn(target);
        tickets.opening(branch.getId(), input(100, 10));
        Ticket transfer = input(40, 0);
        transfer.toBranchId = target.getId();
        String ref = tickets.transfer(branch.getId(), transfer).id;
        tickets.receive(ref, input(35, 0), false);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("60");
        assertThat(ledger.balance(target, item.id).quantity).isEqualByComparingTo("35");
        assertThatThrownBy(() -> tickets.receive(ref, input(35, 0), false)).isInstanceOf(ApiException.class);
    }

    @Test
    void wasteCannotExceedStock() {
        String id = branch.getId();
        tickets.opening(id, input(10, 1));
        Ticket waste = input(11, 0);
        waste.reason = "Hỏng";
        fails("INVALID_FIELDS", 400, () -> tickets.waste(id, waste));
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("10");
        waste.lines.get(0).quantity = BigDecimal.TEN;
        tickets.waste(id, waste);
        assertThat(ledger.balance(branch, item.id).quantity).isZero();
    }

    @Test
    void receiptKeepsOriginalFactorAndPrice() {
        String id = branch.getId();
        Ticket input = input(2, 120000);
        input.supplierId = supplier();
        input.lines.get(0).purchaseFactor = BigDecimal.TEN;
        String ref = tickets.receipt(id, null, input).id;
        item.purchaseFactor = BigDecimal.valueOf(2000);
        catalog.saveIngredient(item.id, item);
        tickets.receipt(id, ref, input);
        tickets.finishReceipt(id, ref, true);
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("2000");
        assertThat(ledger.balance(branch, item.id).avgCost).isEqualTo(120);
        assertThat(db.findById("IMPORT:" + ref + ":" + item.id, Movement.class).unitCost).isEqualTo(120);
    }

    @Test
    void convertKeepsValueHistoryAndRecipe() {
        String id = branch.getId();
        tickets.opening(id, input(5000, 120));
        Recipe used = recipe("rice", 150);
        item.baseUnit = "kg";
        fails("INVALID_FIELDS", 400, () -> catalog.saveIngredient(item.id, item));
        fails("INVALID_FIELDS", 400, () -> catalog.convertUnit(item.id, "g", "l"));
        Ingredient converted = catalog.convertUnit(item.id, "g", "kg");
        assertThat(converted.minStock).isEqualByComparingTo("0.01");
        assertThat(converted.purchaseFactor).isEqualByComparingTo("1");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("5");
        assertThat(ledger.balance(branch, item.id).avgCost).isEqualTo(120000);
        assertThat(db.findById(used.id, Recipe.class).lines.get(0).quantity).isEqualByComparingTo("0.15");
        var history = db.find(org.springframework.data.mongodb.core.query.Query.query(
                org.springframework.data.mongodb.core.query.Criteria.where("ingredientId").is(item.id)), Movement.class);
        StockUnits.normalizeHistory(db, restaurant, history);
        assertThat(history.get(0).quantity).isEqualByComparingTo("5");
        assertThat(db.findById(history.get(0).id, Movement.class).quantity).isEqualByComparingTo("5000");
        tickets.start(id);
        fails("INVALID_FIELDS", 400, () -> catalog.convertUnit(item.id, "kg", "g"));
    }

    @Test
    void unpricedDifferenceRequiresOwner() {
        tickets.opening(branch.getId(), input(10, 0));
        assertThat(count(branch.getId(), 10).status).isEqualTo("CONFIRMED");
        assertThat(count(branch.getId(), 9).status).isEqualTo("PENDING_APPROVAL");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("10");
    }

    @Test
    void catalogUniquenessAndOptionalIndexes() {
        new StockIndexes(db).run(null);
        Supplier supplier = new Supplier();
        supplier.name = "ABC";
        supplier.phone = "123-456";
        Supplier saved = catalog.saveSupplier(null, supplier);
        supplier.name = " abc ";
        supplier.phone = "123456";
        fails("INVALID_FIELDS", 400, () -> catalog.saveSupplier(null, supplier));
        catalog.saveSupplier(saved.id, supplier);
        supplier.phone = "999";
        catalog.saveSupplier(null, supplier);
        Ingredient other = ingredient("Bột", "1", "0");
        other.key = item.key;
        other.restaurantId = restaurant;
        assertThatThrownBy(() -> db.insert(other)).isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @Test
    void changedRecipeRecalculatesAvailability() {
        BranchMenuItemService menu = mock(BranchMenuItemService.class);
        InventoryService service = new InventoryService(db, ledger, tenant, menu, mock(TaskNotifService.class));
        tickets.opening(branch.getId(), input(100, 1));
        Recipe recipe = recipe("dish", 150);
        service.recipeChanged(new RecipeChanged(recipe));
        verify(menu).updateInventoryStatus(branch.getId(), "dish", true);
        recipe.lines = List.of();
        service.recipeChanged(new RecipeChanged(recipe));
        verify(menu).updateInventoryStatus(branch.getId(), "dish", false);
    }

    @Test
    void volumeAndLengthUseExactRatios() {
        item.baseUnit = "ml";
        item.purchaseUnit = "l";
        item = catalog.saveIngredient(item.id, item);
        tickets.opening(branch.getId(), input(750, 36));
        catalog.convertUnit(item.id, "ml", "l");
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("0.75");
        assertThat(ledger.balance(branch, item.id).avgCost).isEqualTo(36000);
        Ingredient roll = ingredient("Roll", "1000", "150");
        roll.baseUnit = "mm";
        roll.purchaseUnit = "m";
        String rollId = catalog.saveIngredient(null, roll).id;
        assertThat(catalog.convertUnit(rollId, "mm", "m").minStock).isEqualByComparingTo("0.15");
    }

    @Test
    void inexactSecondBranchRejectsEntireConversion() {
        tickets.opening(branch.getId(), input(5000, 120));
        var other = ledger.balance(branch, item.id);
        other.id = null;
        other.branchId = "other";
        other.quantity = new BigDecimal("1.5");
        db.insert(other);
        fails("INVALID_FIELDS", 400, () -> catalog.convertUnit(item.id, "g", "kg"));
        assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo("5000");
        assertThat(db.findById(item.id, Ingredient.class).baseUnit).isEqualTo("g");
    }
}
