package com.dineaura.tasknotif;

import com.dineaura.DineauraApplication;
import com.dineaura.branch.Branch;
import com.dineaura.menu.BranchMenuItem;
import com.dineaura.menu.Category;
import com.dineaura.menu.DefaultMenuItem;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF4 - nut chuong thong bao cua nhan vien, goi qua HTTP that (T411: BR4-27, BR4-28, BR4-29). */
@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class TaskNotifIntegrationTest {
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
                        "--app.jwt.secret=dineaura-task-notif-integration-signing-key",
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + port + "/dineaura_task_notif_test");
        mongo = app.getBean(MongoTemplate.class);
        assertThat(mongo.getDb().getName()).isEqualTo("dineaura_task_notif_test");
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
        // BR1-21: OWNER va MANAGER chi goi duoc API quan ly khi nha hang co goi con han.
        restaurant.setSubscriptionId(new ObjectId().toHexString());
        restaurant.setSubscriptionExpireTime(Instant.now().plus(Duration.ofDays(5)));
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

    /** AC4-11: BR4-27 (pham vi), BR4-28 (nguoi dau tien thang). */
    @Test
    void firstStaffTakesACallAndOtherBranchesNeverSeeIt() throws Exception {
        String an = user("An", Role.STAFF, branch.getId());
        String binh = user("Bình", Role.STAFF, branch.getId());
        String owner = user("Chủ", Role.OWNER, null);
        Branch other = new Branch();
        other.setName("Other");
        other.setRestaurantId(restaurant.getId());
        mongo.insert(other);
        String outsider = user("Chi", Role.STAFF, other.getId());

        callStaff("CASH_PAYMENT");
        JsonNode call = only(list(an));
        String take = "/api/task-notifs/" + call.path("id").asText() + "/take";
        assertThat(call.path("type").asText()).isEqualTo("CUSTOMER_CALL");
        assertThat(call.path("description").asText()).isEqualTo("Bàn A1: Muốn trả tiền mặt - Lan");
        assertThat(call.path("link").asText()).isEqualTo("/payments");
        assertThat(call.path("branchName").asText()).isEqualTo("Branch");
        assertThat(call.path("isTaken").asBoolean()).isFalse();
        assertThat(list(owner)).hasSize(1);
        assertThat(list(outsider)).isEmpty();
        assertError(send("PUT", take, outsider, null), 404, "NOT_FOUND");

        assertThat(ok(send("PUT", take, an, null), 200).path("takenByName").asText()).isEqualTo("An");
        assertError(send("PUT", take, binh, null), 409, "TASK_ALREADY_TAKEN");
        assertThat(ok(send("PUT", take, an, null), 200).path("takenByName").asText()).isEqualTo("An");
        assertThat(only(list(binh)).path("isTaken").asBoolean()).isTrue();
    }

    /** BR4-27: Staff khong thay ton kho thap; KDS khong dung duoc; ban ghi qua 24 gio hoac khong co loai bi bo. */
    @Test
    void listHidesLowStockFromStaffAndDropsOldRecords() throws Exception {
        app.getBean(TaskNotifService.class).lowStock("Thịt bò", restaurant.getId(), branch.getId());
        insertRaw("NEW_ORDER", Instant.now().minus(Duration.ofHours(25)));
        insertRaw(null, Instant.now());

        assertThat(list(user("An", Role.STAFF, branch.getId()))).isEmpty();
        assertThat(only(list(user("Chủ", Role.OWNER, null))).path("type").asText()).isEqualTo("LOW_STOCK");
        String manager = user("Quản lý", Role.MANAGER, null);
        mongo.updateFirst(query(where("id").is(branch.getId())), new Update().set("managerIds",
                List.of(new ObjectId(app.getBean(JwtService.class).parse(manager, JwtService.TYPE_ACCESS).getSubject()))), Branch.class);
        assertThat(only(list(manager)).path("type").asText()).isEqualTo("LOW_STOCK");
        assertThat(send("GET", "/api/task-notifs", user("Bếp", Role.KDS, branch.getId()), null).statusCode()).isEqualTo(403);
        assertThat(send("GET", "/api/task-notifs", null, null).statusCode()).isEqualTo(401);
    }

    /** AC4-12: BR4-29. */
    @Test
    void confirmingAndServingAnOrderTakesItsNotifications() throws Exception {
        String staff = user("An", Role.STAFF, branch.getId());
        String guest = ok(enter(table, "Lan"), 201).path("guestToken").asText();
        String orderId = ok(send("POST", ordersPath(), guest, order("Lan")), 200).path("_id").asText();
        assertThat(only(list(staff)).path("description").asText()).isEqualTo("Bàn A1 có đơn chờ duyệt.");

        String api = "/api/branches/" + branch.getId();
        ok(send("PUT", api + "/orders/" + orderId + "/confirm", staff, null), 200);
        assertThat(only(list(staff)).path("takenByName").asText()).isEqualTo("An");

        String item = mongo.getCollection("orderitems").find(new Document("orderId", new ObjectId(orderId))).first()
                .getObjectId("_id").toHexString();
        for (String status : List.of("cooking", "ready")) {
            ok(send("PUT", api + "/kitchen/items/" + item + "/status", staff, Map.of("status", status)), 200);
        }
        JsonNode ready = list(staff).get(0);
        assertThat(ready.path("type").asText()).isEqualTo("ORDER_READY");
        assertThat(ready.path("description").asText()).isEqualTo("Bàn A1: Phở bò x2 chờ mang ra.");
        assertThat(ready.path("isTaken").asBoolean()).isFalse();
        ok(send("PUT", api + "/kitchen/items/" + item + "/status", staff, Map.of("status", "served")), 200);
        assertThat(list(staff)).hasSize(2).allMatch(n -> n.path("isTaken").asBoolean());
    }

    private void callStaff(String requestType) throws Exception {
        String guest = ok(enter(table, "Lan"), 201).path("guestToken").asText();
        ok(send("POST", "/api/customer/call-staff", guest, Map.of("requestType", requestType, "note", "Lan")), 200);
    }

    private JsonNode list(String token) throws Exception {
        return ok(send("GET", "/api/task-notifs", token, null), 200);
    }

    private static JsonNode only(JsonNode list) {
        assertThat(list).hasSize(1);
        return list.get(0);
    }

    private void insertRaw(String type, Instant createdAt) {
        mongo.getCollection("tasknotifs").insertOne(new Document("branchId", new ObjectId(branch.getId()))
                .append("title", "New order").append("type", type).append("createdAt", java.util.Date.from(createdAt)));
    }

    private String user(String name, Role role, String branchId) {
        User user = new User();
        user.setId(role == Role.OWNER ? restaurant.getOwnerId() : new ObjectId().toHexString());
        user.setName(name);
        user.setEmail(user.getId() + "@x.test");
        user.setRole(role);
        user.setRestaurantId(restaurant.getId());
        user.setBranchId(branchId);
        mongo.insert(user);
        return app.getBean(JwtService.class).accessToken(user);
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
