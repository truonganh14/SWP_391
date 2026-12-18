package com.dineaura.customer;

import com.dineaura.DineauraApplication;
import com.dineaura.branch.Branch;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.Category;
import com.dineaura.menu.DefaultMenuItem;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.room.Room;
import com.dineaura.table.Table;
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
