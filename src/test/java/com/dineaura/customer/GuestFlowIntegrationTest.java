package com.dineaura.customer;

import com.dineaura.DineauraApplication;
import com.dineaura.branch.Branch;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.Category;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.order.Order;
import com.dineaura.restaurant.BankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.room.Room;
import com.dineaura.security.JwtService;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF4 - khach vao ban, gio chung, dat mon va phien da tra tien, goi qua HTTP that (T401, T402, T403, T406). */
@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class GuestFlowIntegrationTest {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path data;
    private static Process mongod;
    private static ServletWebServerApplicationContext app;
    private static MongoTemplate mongo;

    private Restaurant restaurant;
    private Branch branch;
    private Room room;
    private Table table;
    private String itemId;

    @BeforeAll
    static void start() throws Exception {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        mongod = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(port))
                .redirectErrorStream(true).redirectOutput(data.resolve("mongod.log").toFile()).start();
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.address=127.0.0.1", "--server.port=0",
                        "--app.jwt.secret=dineaura-guest-flow-integration-signing-key",
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + port + "/dineaura_guest_flow_test");
        mongo = app.getBean(MongoTemplate.class);
        assertThat(mongo.getDb().getName()).isEqualTo("dineaura_guest_flow_test");
    }

    @AfterAll
    static void stop() throws Exception {
        try {
            if (app != null) app.close();
        } finally {
            if (mongod != null && mongod.isAlive()) {
                assertThat(mongod.destroyForcibly().waitFor(10, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    @BeforeEach
    void fixtures() {
        restaurant = new Restaurant();
        restaurant.setId(new ObjectId().toHexString());
        restaurant.setOwnerId(new ObjectId().toHexString());
        restaurant.setName("Restaurant");
        restaurant.setSlug(restaurant.getId());
        restaurant.setStatus(RestaurantStatus.active);
        mongo.insert(restaurant);
        branch = new Branch();
        branch.setName("Branch");
        branch.setRestaurantId(restaurant.getId());
        mongo.insert(branch);
        room = new Room();
        room.setName("Room");
        room.setRestaurantId(restaurant.getId());
        room.setBranchId(branch.getId());
        mongo.insert(room);
        table = new Table();
        table.setName("A1");
        table.setCapacity(4);
        table.setRestaurantId(restaurant.getId());
        table.setBranchId(branch.getId());
        table.setRoomId(room.getId());
        mongo.insert(table);

        Category category = new Category();
        category.setRestaurantId(restaurant.getId());
        category.setName("Món chính");
        mongo.insert(category);
        DefaultMenuItem item = new DefaultMenuItem();
        item.setRestaurantId(restaurant.getId());
        item.setCategoryId(category.getId());
        item.setName("Phở bò");
        item.setBasePrice(50000d);
        mongo.insert(item);
        itemId = item.getId();
        BranchMenuItem assigned = new BranchMenuItem();
        assigned.setRestaurantId(restaurant.getId());
        assigned.setBranchId(branch.getId());
        assigned.setDefaultMenuItemId(itemId);
        mongo.insert(assigned);
    }

    /** BR4-1, BR2-10, INV-1. */
    @Test
    void guestsScanningTheSameTableTogetherShareOneSessionAndHoldTheTable() throws Exception {
        List<CompletableFuture<HttpResponse<String>>> scans = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            scans.add(HTTP.sendAsync(request("POST", authPath(table), null, Map.of("name", "Khách " + i)),
                    HttpResponse.BodyHandlers.ofString()));
        }
        List<String> sessions = new ArrayList<>();
        String token = null;
        for (var scan : scans) {
            JsonNode body = ok(scan.join(), 201);
            sessions.add(body.path("session").path("_id").asText());
            token = body.path("guestToken").asText();
        }

        assertThat(sessions).hasSize(6).containsOnly(sessions.get(0));
        assertThat(sessions.get(0)).isNotBlank();
        assertThat(openSessions(table)).isEqualTo(1);
        assertThat(mongo.findById(table.getId(), Table.class).getIsAvailable()).isFalse();
        assertThat(mongo.findById(sessions.get(0), GuestSession.class).getHasOrder()).isFalse();
        assertThat(app.getBean(GuestTokenService.class).expiresAt(token))
                .isCloseTo(Instant.now().plus(Duration.ofHours(12)), within(1, java.time.temporal.ChronoUnit.MINUTES));
        assertThat(ok(send("GET", "/api/customer/cart", token, null), 200).path("sessionId").asText())
                .isEqualTo(sessions.get(0));
    }

    /** BR4-1: du lieu cu thieu restaurantId/branchId van dung lai phien, khong mo phien thu hai. */
    @Test
    void legacyOpenSessionIsCompletedInsteadOfOpeningAnother() throws Exception {
        ObjectId legacy = new ObjectId();
        mongo.getCollection("guestsessions").insertOne(new Document("_id", legacy)
                .append("tableId", new ObjectId(table.getId())).append("createdAt", new java.util.Date()));
        assertThat(ok(enter(table, "An"), 201).path("session").path("_id").asText()).isEqualTo(legacy.toHexString());
        assertThat(openSessions(table)).isEqualTo(1);
        assertThat(mongo.findById(table.getId(), Table.class).getIsAvailable()).isFalse();
    }

    /** BR4-2. */
    @Test
    void rejectsGuestsWhenTheTableBranchOrRestaurantIsNotUsable() throws Exception {
        Branch other = new Branch();
        other.setName("Other");
        other.setRestaurantId(restaurant.getId());
        mongo.insert(other);
        assertThat(send("POST", "/api/customer/auth/" + restaurant.getId() + "/" + other.getId() + "/" + table.getId(),
                null, Map.of("name", "An")).statusCode()).isEqualTo(404);

        switchField(Table.class, table.getId(), "isActive", false);
        assertThat(enter(table, "An").statusCode()).isEqualTo(404);
        switchField(Table.class, table.getId(), "isActive", true);

        switchField(Branch.class, branch.getId(), "isActive", false);
        assertThat(enter(table, "An").statusCode()).isEqualTo(400);
        switchField(Branch.class, branch.getId(), "isActive", true);

        switchField(Restaurant.class, restaurant.getId(), "status", RestaurantStatus.inactive);
        assertThat(enter(table, "An").statusCode()).isEqualTo(400);

        assertThat(openSessions(table)).isZero();
        assertThat(mongo.findById(table.getId(), Table.class).getIsAvailable()).isTrue();
    }

    /** BR4-3, BR4-24, BR4-11. */
    @Test
    void guestsShareOneCartOrderOccupiesTheTableAndAPaidSessionIsClosedForChanges() throws Exception {
        JsonNode first = ok(enter(table, "An"), 201);
        String an = first.path("guestToken").asText();
        String binh = ok(enter(table, "Bình"), 201).path("guestToken").asText();
        String sessionId = first.path("session").path("_id").asText();

        ok(send("POST", "/api/customer/cart/items", an, Map.of("menuItemId", itemId, "quantity", 2)), 200);
        ok(send("POST", "/api/customer/cart/items", binh, Map.of("menuItemId", itemId, "quantity", 1)), 200);
        assertThat(ok(send("GET", "/api/customer/cart", an, null), 200).path("totalQuantity").asInt()).isEqualTo(3);

        JsonNode order = ok(send("POST", ordersPath(), an, order("An")), 200);
        assertThat(mongo.findById(sessionId, GuestSession.class).getHasOrder()).isTrue();
        assertThat(mongo.findById(table.getId(), Table.class).getIsAvailable()).isFalse();

        mongo.getCollection("payments").insertOne(new Document("restaurantId", new ObjectId(restaurant.getId()))
                .append("sessionId", new ObjectId(sessionId)).append("paymentSuccess", true));
        assertError(send("POST", ordersPath(), an, order("An")), 400, "NOT_ALLOW_UPDATE");
        String orderItem = mongo.getCollection("orderitems")
                .find(new Document("orderId", new ObjectId(order.path("_id").asText()))).first()
                .getObjectId("_id").toHexString();
        assertError(send("PUT", "/api/customer/orders/" + order.path("_id").asText(), an, Map.of("orderItems",
                List.of(Map.of("orderItemId", orderItem, "quantity", 0, "updatedBy", "An")))), 400, "NOT_ALLOW_UPDATE");
    }

    /** BR2-23, BR4-30: giu phien, gio, don va trang thai mon; ban cu trong, don mang ban moi. */
    @Test
    void staffMovesAGuestSessionWithItsOrdersToAnotherTable() throws Exception {
        Table target = anotherTable(branch, room, "B2");
        String staff = staffToken(Role.STAFF, branch);
        JsonNode first = ok(enter(table, "An"), 201);
        String an = first.path("guestToken").asText();
        String sessionId = first.path("session").path("_id").asText();
        String orderId = ok(send("POST", ordersPath(), an, order("An")), 200).path("_id").asText();
        setItemStatus(orderId, "cooking");
        ok(send("POST", "/api/customer/cart/items", an, Map.of("menuItemId", itemId, "quantity", 3)), 200);
        // Khach quet QR ban moi truoc khi nhan vien chuyen: phien trong do duoc dong.
        String early = ok(enter(target, "Bình"), 201).path("guestToken").asText();

        JsonNode moved = ok(transfer(staff, table, sessionId, target), 200);
        assertThat(moved.path("tableId").asText()).isEqualTo(target.getId());
        assertThat(moved.path("tableName").asText()).isEqualTo("B2");

        assertThat(openSessions(table)).isZero();
        assertThat(openSessions(target)).isEqualTo(1);
        assertThat(mongo.findById(table.getId(), Table.class).getIsAvailable()).isTrue();
        assertThat(mongo.findById(target.getId(), Table.class).getIsAvailable()).isFalse();
        Order order = mongo.findById(orderId, Order.class);
        assertThat(order.getTableId()).isEqualTo(target.getId());
        assertThat(order.getGuestSessionId()).isEqualTo(sessionId);
        assertThat(mongo.getCollection("orders").find(new Document("_id", new ObjectId(orderId))).first().get("tableId"))
                .isEqualTo(new ObjectId(target.getId()));

        JsonNode cart = ok(send("GET", "/api/customer/cart", an, null), 200);
        assertThat(cart.path("tableId").asText()).isEqualTo(target.getId());
        assertThat(cart.path("totalQuantity").asInt()).isEqualTo(3);
        for (Table asked : List.of(table, target)) {
            JsonNode orders = ok(send("GET", "/api/customer/orders/" + asked.getId(), an, null), 200).path("order");
            assertThat(orders).hasSize(1);
            assertThat(orders.get(0).path("orderItems").get(0).path("status").asText()).isEqualTo("cooking");
        }
        ok(send("POST", ordersPath(), an, order("An")), 200);

        assertError(send("GET", "/api/customer/cart", early, null), 401, "TOKEN_EXPIRED");
        assertThat(ok(enter(target, "Bình"), 201).path("session").path("_id").asText()).isEqualTo(sessionId);
        assertThat(ok(enter(table, "Khách mới"), 201).path("session").path("_id").asText()).isNotEqualTo(sessionId);
        assertThat(mongo.getCollection("audit_logs").countDocuments(new Document("action", "TABLE_SESSION_MOVED")
                .append("branchId", new ObjectId(branch.getId())))
                + mongo.getCollection("audit_logs").countDocuments(new Document("action", "TABLE_SESSION_MOVED")
                .append("branchId", branch.getId()))).isEqualTo(1);
    }

    /** BR2-23: tu choi thi khong doi gi. */
    @Test
    void transferIsRefusedWithoutChangingAnything() throws Exception {
        Table target = anotherTable(branch, room, "B2");
        Branch otherBranch = new Branch();
        otherBranch.setName("Other");
        otherBranch.setRestaurantId(restaurant.getId());
        mongo.insert(otherBranch);
        Room otherRoom = new Room();
        otherRoom.setName("Other room");
        otherRoom.setRestaurantId(restaurant.getId());
        otherRoom.setBranchId(otherBranch.getId());
        mongo.insert(otherRoom);
        Table elsewhere = anotherTable(otherBranch, otherRoom, "C1");
        String staff = staffToken(Role.STAFF, branch);
        String owner = staffToken(Role.OWNER, branch);
        JsonNode first = ok(enter(table, "An"), 201);
        String sessionId = first.path("session").path("_id").asText();
        String orderId = ok(send("POST", ordersPath(), first.path("guestToken").asText(), order("An")), 200)
                .path("_id").asText();
        String busy = ok(enter(target, "Bình"), 201).path("guestToken").asText();
        String busyOrder = ok(send("POST", ordersPath(), busy, order("Bình")), 200).path("_id").asText();

        assertError(transfer(staff, table, sessionId, target), 409, "TARGET_TABLE_OCCUPIED");
        setItemStatus(busyOrder, "cancelled");
        assertError(transfer(staff, target, sessionId, table), 409, "SESSION_NOT_OPEN");
        assertError(transfer(staff, table, sessionId, table), 400, "SAME_TABLE");
        assertThat(transfer(staff, table, sessionId, elsewhere).statusCode()).isEqualTo(404);
        assertError(transfer(owner, table, sessionId, elsewhere), 409, "TABLE_BRANCH_MISMATCH");
        assertThat(transfer(staffToken(Role.KDS, branch), table, sessionId, target).statusCode()).isEqualTo(403);
        assertThat(transfer(staffToken(Role.STAFF, otherBranch), table, sessionId, target).statusCode()).isEqualTo(404);
        switchField(Table.class, target.getId(), "isActive", false);
        assertError(transfer(staff, table, sessionId, target), 409, "TABLE_INACTIVE");
        switchField(Table.class, target.getId(), "isActive", true);
        mongo.getCollection("payments").insertOne(new Document("restaurantId", new ObjectId(restaurant.getId()))
                .append("sessionId", new ObjectId(sessionId)).append("paymentSuccess", true));
        assertError(transfer(staff, table, sessionId, target), 409, "SESSION_ALREADY_PAID");

        assertThat(mongo.findById(sessionId, GuestSession.class).getTableId()).isEqualTo(table.getId());
        assertThat(mongo.findById(orderId, Order.class).getTableId()).isEqualTo(table.getId());
        assertThat(openSessions(target)).isEqualTo(1);
        ok(send("GET", "/api/customer/cart", busy, null), 200);
    }

    /** BR2-23: hai nhan vien cung chuyen mot phien sang hai ban khac nhau. */
    @Test
    void onlyOneOfTwoStaffMovesTheSameSession() throws Exception {
        Table second = anotherTable(branch, room, "B2");
        Table third = anotherTable(branch, room, "B3");
        String staff = staffToken(Role.STAFF, branch);
        JsonNode first = ok(enter(table, "An"), 201);
        String sessionId = first.path("session").path("_id").asText();
        String orderId = ok(send("POST", ordersPath(), first.path("guestToken").asText(), order("An")), 200)
                .path("_id").asText();

        var toSecond = HTTP.sendAsync(transferRequest(staff, table, sessionId, second), HttpResponse.BodyHandlers.ofString());
        var toThird = HTTP.sendAsync(transferRequest(staff, table, sessionId, third), HttpResponse.BodyHandlers.ofString());
        assertThat(List.of(toSecond.join().statusCode(), toThird.join().statusCode()))
                .containsExactlyInAnyOrder(200, 409);

        String current = mongo.findById(sessionId, GuestSession.class).getTableId();
        assertThat(current).isIn(second.getId(), third.getId());
        assertThat(mongo.findById(orderId, Order.class).getTableId()).isEqualTo(current);
        for (Table each : List.of(table, second, third)) {
            assertThat(openSessions(each)).isEqualTo(each.getId().equals(current) ? 1 : 0);
            assertThat(mongo.findById(each.getId(), Table.class).getIsAvailable()).isEqualTo(!each.getId().equals(current));
        }
    }

    /** BR3-36, AC3-14: QR tao o ban cu, xac nhan sau khi chuyen thi ban moi duoc tra ve trong. */
    @Test
    void paymentAfterATransferFreesTheNewTable() throws Exception {
        BankAccount bank = new BankAccount();
        bank.setBankPin("970436");
        bank.setAccountNumber("123456789");
        bank.setAccountName("NHA HANG");
        switchField(Restaurant.class, restaurant.getId(), "defaultBankAccount", bank);
        Table target = anotherTable(branch, room, "B2");
        String staff = staffToken(Role.STAFF, branch);
        JsonNode first = ok(enter(table, "An"), 201);
        String an = first.path("guestToken").asText();
        String sessionId = first.path("session").path("_id").asText();
        String orderId = ok(send("POST", ordersPath(), an, order("An")), 200).path("_id").asText();
        setItemStatus(orderId, "served");
        JsonNode payment = ok(send("POST", "/api/customer/payment/pay-online", an, Map.of("restaurantId",
                restaurant.getId(), "branchId", branch.getId(), "tableId", table.getId())), 200).path("payment");

        ok(transfer(staff, table, sessionId, target), 200);
        // Khach khac ngoi vao ban cu: thanh toan cua phien da chuyen khong duoc dong phien nay.
        String newcomer = ok(enter(table, "Khách mới"), 201).path("guestToken").asText();
        JsonNode paid = ok(send("POST", "/api/payments/" + payment.path("id").asText() + "/confirm", staff,
                Map.of("amount", payment.path("amount").asLong(), "bankReference", "REF1")), 200);

        assertThat(paid.path("invoice").path("tableId").asText()).isEqualTo(target.getId());
        assertThat(openSessions(target)).isZero();
        assertThat(mongo.findById(target.getId(), Table.class).getIsAvailable()).isTrue();
        assertThat(openSessions(table)).isEqualTo(1);
        ok(send("GET", "/api/customer/cart", newcomer, null), 200);
    }

    /** BR6-1: khong token hoac token sai thi bi tu choi ket noi, khong vao phong nao; token dung thi vao duoc. */
    @Test
    void socketIoAcceptsOnlyValidTokens() throws Exception {
        assertThat(socketConnect("40")).startsWith("44").contains("message");
        assertThat(socketConnect("40{\"token\":\"not-a-token\"}")).startsWith("44");
        String token = ok(enter(table, "An"), 201).path("guestToken").asText();
        assertThat(socketConnect("40{\"token\":\"" + token + "\"}")).startsWith("40{");
    }

    /** Bat tay Engine.IO v4 qua polling roi gui goi CONNECT, tra ve goi server tra loi. */
    private static String socketConnect(String packet) throws Exception {
        String url = "http://127.0.0.1:" + app.getWebServer().getPort() + "/socket.io/?EIO=4&transport=polling";
        String open = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build(),
                HttpResponse.BodyHandlers.ofString()).body();
        String session = url + "&sid=" + JSON.readTree(open.substring(1)).path("sid").asText();
        var reply = HTTP.sendAsync(HttpRequest.newBuilder(URI.create(session)).timeout(Duration.ofSeconds(10)).build(),
                HttpResponse.BodyHandlers.ofString());
        HTTP.send(HttpRequest.newBuilder(URI.create(session)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "text/plain;charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(packet)).build(), HttpResponse.BodyHandlers.ofString());
        return reply.get(10, TimeUnit.SECONDS).body();
    }

    private Map<String, ?> order(String guest) {
        return Map.of("orderItems", List.of(Map.of("menuItemId", itemId, "quantity", 2, "createdBy", guest)));
    }

    private String ordersPath() {
        return "/api/customer/orders/" + restaurant.getId() + "/" + branch.getId();
    }

    private String authPath(Table target) {
        return "/api/customer/auth/" + restaurant.getId() + "/" + branch.getId() + "/" + target.getId();
    }

    private HttpResponse<String> enter(Table target, String name) throws Exception {
        return send("POST", authPath(target), null, Map.of("name", name));
    }

    private Table anotherTable(Branch inBranch, Room inRoom, String name) {
        Table other = new Table();
        other.setName(name);
        other.setCapacity(4);
        other.setRestaurantId(restaurant.getId());
        other.setBranchId(inBranch.getId());
        other.setRoomId(inRoom.getId());
        return mongo.insert(other);
    }

    private String staffToken(Role role, Branch inBranch) {
        if (role == Role.OWNER) {
            // OWNER can goi con han (BR1-21).
            ObjectId plan = new ObjectId();
            mongo.getCollection("subscriptions").insertOne(new Document("_id", plan).append("allowedRightKeys", List.of("manage_table")));
            switchField(Restaurant.class, restaurant.getId(), "subscriptionId", plan.toHexString());
            switchField(Restaurant.class, restaurant.getId(), "subscriptionExpireTime", Instant.now().plusSeconds(3600));
        }
        User user = new User();
        user.setName(role.name());
        user.setEmail(new ObjectId().toHexString() + "@example.test");
        user.setRole(role);
        user.setRestaurantId(restaurant.getId());
        if (role != Role.OWNER) user.setBranchId(inBranch.getId());
        mongo.insert(user);
        if (role == Role.OWNER) switchField(Restaurant.class, restaurant.getId(), "ownerId", user.getId());
        return app.getBean(JwtService.class).accessToken(user);
    }

    private static HttpRequest transferRequest(String token, Table from, String sessionId, Table to) throws Exception {
        return request("PUT", "/api/tables/transfer-session", token, Map.of("tableId", from.getId(),
                "guestSessionId", sessionId, "targetTableId", to.getId()));
    }

    private static HttpResponse<String> transfer(String token, Table from, String sessionId, Table to) throws Exception {
        return HTTP.send(transferRequest(token, from, sessionId, to), HttpResponse.BodyHandlers.ofString());
    }

    private static void setItemStatus(String orderId, String status) {
        mongo.getCollection("orderitems").updateMany(new Document("orderId", new ObjectId(orderId)),
                new Document("$set", new Document("status", status)));
    }

    private static long openSessions(Table target) {
        return mongo.getCollection("guestsessions").countDocuments(
                new Document("tableId", new ObjectId(target.getId())).append("endedAt", null));
    }

    private static void switchField(Class<?> type, String id, String field, Object value) {
        mongo.updateFirst(query(where("id").is(id)), Update.update(field, value), type);
    }

    private static HttpRequest request(String method, String path, String token, Map<String, ?> body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + app.getWebServer().getPort() + path))
                .timeout(Duration.ofSeconds(25)).header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();
    }

    private static HttpResponse<String> send(String method, String path, String token, Map<String, ?> body) throws Exception {
        return HTTP.send(request(method, path, token, body), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode ok(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return JSON.readTree(response.body()).path("data");
    }

    private static void assertError(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(JSON.readTree(response.body()).path("errorCode").asText()).isEqualTo(code);
    }
}
