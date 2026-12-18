package com.dineaura.table;

import com.dineaura.DineauraApplication;
import com.dineaura.activity.AuditLog;
import com.dineaura.branch.Branch;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.security.JwtService;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class RoomTableIntegrationTest {
    private static final String DATABASE = "dineaura_room_table_test";
    private static final String ROOMS = "/api/rooms/";
    private static final String TABLES = "/api/tables/";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path data;
    private static Process mongod;
    private static ServletWebServerApplicationContext app;
    private static MongoTemplate mongo;
    private static JwtService jwt;
    private static int mongoPort;

    private Tenant a;
    private Tenant b;
    private Branch a2;
    private Branch a3;
    private Room destination;
    private Room anotherBranch;
    private User manager;
    private User staff;

    @BeforeAll
    static void start() throws Exception {
        try (var socket = new ServerSocket(0)) {
            mongoPort = socket.getLocalPort();
        }
        mongod = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(mongoPort))
                .redirectErrorStream(true).redirectOutput(data.resolve("mongod.log").toFile()).start();
        app = startApp();
        mongo = app.getBean(MongoTemplate.class);
        assertThat(mongo.getDb().getName()).isEqualTo(DATABASE);
        mongo.executeCommand(new Document("ping", 1));
        jwt = app.getBean(JwtService.class);
    }

    private static ServletWebServerApplicationContext startApp() {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.address=127.0.0.1", "--server.port=0",
                        "--app.jwt.secret=dineaura-room-table-integration-signing-key",
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + mongoPort + "/" + DATABASE);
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
        a = tenant();
        b = tenant();
        manager = user(Role.MANAGER, a.id(), null);
        staff = user(Role.STAFF, a.id(), a.branch().getId());
        a2 = branch(a.id());
        a3 = branch(a.id(), manager);
        anotherBranch = room(a2);
        destination = room(a.branch());
        mongo.updateFirst(query(where("id").is(a.branch().getId())),
                new Update().addToSet("managerIds", manager.getId()), Branch.class);
    }

    @Test
    void exposesExistingSoftDeleteFlagForQrEligibilityWithoutWritingItForNewTables() throws Exception {
        JsonNode created = data(send("POST", TABLES, a.owner(), Map.of("roomId", a.room().getId(),
                "name", "QR table", "capacity", 4, "isDeleted", true)), 201);
        assertThat(created.has("isDeleted")).isFalse();
        assertThat(raw("tables", created)).doesNotContainKey("isDeleted");

        var id = new ObjectId(created.path("id").asText());
        mongo.getCollection("tables").updateOne(new Document("_id", id), new Document("$set", new Document("isDeleted", true)));
        JsonNode tables = data(send("GET", TABLES + a.room().getId(), a.owner(), null), 200);
        JsonNode listed = StreamSupport.stream(tables.spliterator(), false)
                .filter(table -> id.toHexString().equals(table.path("id").asText())).findFirst().orElseThrow();
        assertThat(listed.path("isDeleted").asBoolean()).isTrue();
        error(send("GET", TABLES + a.room().getId(), b.owner(), null), 404);
    }

    @Test
    void createsRoomsWithVerifiedParentDefaultsBsonIdsAndAuditFields() throws Exception {
        JsonNode body = data(send("POST", ROOMS, a.owner(), Map.of("branchId", a.branch().getId(), "name", "  Patio ",
                "restaurantId", b.id(), "_id", b.room().getId(), "isActive", false, "isSeed", true,
                "numberOfTable", 99, "createdAt", "2000-01-01T00:00:00Z")), 200);
        assertThat(body.path("name").asText()).isEqualTo("Patio");
        assertThat(body.path("id").asText()).isEqualTo(body.path("_id").asText()).isNotEqualTo(b.room().getId());
        assertThat(body.path("numberOfTable").asInt()).isZero();
        assertThat(body.path("isActive").asBoolean()).isTrue();
        assertThat(body.path("isSeed").asBoolean(true)).isFalse();
        Document stored = raw("rooms", body);
        assertThat(stored.getObjectId("restaurantId")).isEqualTo(new ObjectId(a.id()));
        assertThat(stored.getObjectId("branchId")).isEqualTo(new ObjectId(a.branch().getId()));
        assertThat(stored.getDate("createdAt").toInstant()).isAfter(Instant.parse("2001-01-01T00:00:00Z"));
        assertThat(stored.getDate("updatedAt")).isNotNull();
        error(send("POST", ROOMS, a.owner(), Map.of("branchId", b.branch().getId(), "name", "Foreign")), 404);
        error(send("POST", ROOMS, a.owner(), Map.of("branchId", "bad", "name", "Invalid")), 400);
        error(send("POST", ROOMS, a.owner(), Map.of("branchId", a.branch().getId(), "name", "  ")), 400);
        mongo.updateFirst(query(where("id").is(a2.getId())), Update.update("isActive", false), Branch.class);
        error(send("POST", ROOMS, a.owner(), Map.of("branchId", a2.getId(), "name", "Closed")), 409);
    }

    @Test
    void listsRoomsByTenantAndBranchAndRejectsInvalidLinks() throws Exception {
        Room badRoom = new Room();
        badRoom.setName("Wrong branch");
        badRoom.setRestaurantId(a.id());
        badRoom.setBranchId(b.branch().getId());
        mongo.insert(badRoom);
        assertThat(ids(data(send("GET", ROOMS, a.owner(), null), 200)))
                .containsExactlyInAnyOrder(a.room().getId(), destination.getId(), anotherBranch.getId());
        assertThat(ids(data(send("GET", ROOMS + a.branch().getId(), a.owner(), null), 200)))
                .containsExactlyInAnyOrder(a.room().getId(), destination.getId());
        assertThat(ids(data(send("GET", ROOMS, manager, null), 200)))
                .containsExactlyInAnyOrder(a.room().getId(), destination.getId());
        assertThat(ids(data(send("GET", ROOMS, staff, null), 200)))
                .containsExactlyInAnyOrder(a.room().getId(), destination.getId());
        error(send("GET", ROOMS + a2.getId(), manager, null), 404);
        error(send("GET", ROOMS + b.branch().getId(), a.owner(), null), 404);
        error(send("GET", ROOMS + "invalid", a.owner(), null), 400);
    }

    @Test
    void renamesAndChangesRoomStatusWithoutCascadingToTables() throws Exception {
        String route = ROOMS + a.room().getId();
        mongo.updateFirst(query(where("id").is(a.room().getId())),
                Update.update("updatedAt", Instant.parse("2000-01-01T00:00:00Z")), Room.class);
        JsonNode renamed = data(send("PUT", route, manager, Map.of("name", "Other room",
                "branchId", a2.getId(), "restaurantId", b.id())), 200);
        assertThat(renamed.path("name").asText()).isEqualTo("Other room");
        assertThat(renamed.path("branchId").asText()).isEqualTo(a.branch().getId());
        assertThat(raw("rooms", renamed).getDate("updatedAt").toInstant())
                .isAfter(Instant.parse("2000-01-01T00:00:00Z"));
        assertThat(data(send("PUT", route + "/deactive", a.owner(), null), 200)
                .path("isActive").asBoolean(true)).isFalse();
        assertThat(mongo.findById(a.table().getId(), Table.class).getIsActive()).isTrue();
        assertThat(data(send("PUT", route + "/active", a.owner(), null), 200)
                .path("isActive").asBoolean()).isTrue();
        error(send("PUT", ROOMS + b.room().getId(), a.owner(), Map.of("name", "Foreign")), 404);
        error(send("PUT", ROOMS + anotherBranch.getId(), manager, Map.of("name", "Unassigned")), 404);
        error(send("PUT", route, staff, Map.of("name", "Denied")), 403);
    }

    @Test
    void validatesWholeRoomBulkBeforeChangingAnything() throws Exception {
        String route = ROOMS + "bulk-deactive";
        error(send("PUT", route, a.owner(), Map.of("roomIds", List.of(a.room().getId(), b.room().getId()))), 404);
        error(send("PUT", route, a.owner(), Map.of("roomIds", List.of(a.room().getId(), "bad"))), 400);
        error(send("PUT", route, a.owner(), Map.of("roomIds", List.of(a.room().getId(), a.room().getId()))), 400);
        error(send("PUT", route, a.owner(), Map.of("roomIds", List.of())), 400);
        assertThat(mongo.findById(a.room().getId(), Room.class).getIsActive()).isTrue();
        var input = Map.of("roomIds", List.of(a.room().getId(), destination.getId()));
        assertThat(data(send("PUT", route, manager, input), 200).path("modifiedCount").asInt()).isEqualTo(2);
        assertThat(data(send("PUT", route, manager, input), 200).path("modifiedCount").asInt()).isZero();
        assertThat(mongo.findById(destination.getId(), Room.class).getIsActive()).isFalse();
    }

    @Test
    void createsTablesAndRepairsLegacyStoredCountsWithCorrectBsonAndDefaults() throws Exception {
        mongo.updateFirst(query(where("id").is(a.room().getId())), Update.update("numberOfTable", 99), Room.class);
        JsonNode entry = data(send("POST", TABLES, manager, Map.of("roomId", a.room().getId(), "name", " T02 ",
                "capacity", 4, "isAvailable", false, "isActive", false, "isSeed", true, "restaurantId", b.id())), 201);
        assertThat(entry.path("name").asText()).isEqualTo("T02");
        assertThat(entry.path("capacity").asInt()).isEqualTo(4);
        assertThat(entry.path("isActive").asBoolean()).isTrue();
        assertThat(entry.path("isAvailable").asBoolean()).isTrue();
        assertThat(entry.path("isSeed").asBoolean(true)).isFalse();
        Document stored = raw("tables", entry);
        assertThat(stored.getObjectId("restaurantId")).isEqualTo(new ObjectId(a.id()));
        assertThat(stored.getObjectId("branchId")).isEqualTo(new ObjectId(a.branch().getId()));
        assertThat(stored.getObjectId("roomId")).isEqualTo(new ObjectId(a.room().getId()));
        assertThat(stored.getDate("createdAt")).isNotNull();
        assertThat(stored.getDate("updatedAt")).isNotNull();
        assertCount(a.room(), 2);
        error(send("POST", TABLES, a.owner(), Map.of("roomId", a.room().getId(), "branchId", a2.getId(),
                "name", "Mismatch", "capacity", 4)), 409);
        error(send("POST", TABLES, a.owner(), Map.of("roomId", b.room().getId(), "name", "Foreign", "capacity", 4)), 404);
        for (Object invalid : List.of(0, -1, 1.2, "4", 2147483648L)) {
            error(send("POST", TABLES, a.owner(), Map.of("roomId", a.room().getId(), "name", "T03",
                    "capacity", invalid)), 400);
        }
        data(send("PUT", ROOMS + destination.getId() + "/deactive", a.owner(), null), 200);
        error(send("POST", TABLES, a.owner(), Map.of("roomId", destination.getId(), "name", "Closed", "capacity", 4)), 409);
    }

    /** BR4-19: khach chi nhan ban cua minh; phong doc duoc ca tham chieu cu dang chuoi, khong lo phong ngoai pham vi. */
    @Test
    void customerTableLookupReturnsOnlyTheirTableAndScopesRoomNames() throws Exception {
        var legacyId = new ObjectId();
        mongo.getCollection("rooms").insertOne(new Document("_id", legacyId)
                .append("restaurantId", a.id()).append("branchId", a.branch().getId())
                .append("name", "Legacy room").append("_class", "com.dineaura.table.Room"));
        var foreignTenantRoom = new ObjectId();
        mongo.getCollection("rooms").insertOne(new Document("_id", foreignTenantRoom)
                .append("restaurantId", new ObjectId(b.id())).append("branchId", new ObjectId(a.branch().getId()))
                .append("name", "Foreign tenant room"));
        String base = "/api/customer/restaurants/" + a.id() + "/" + a.branch().getId();

        JsonNode own = data(send("GET", base + "?tableId=" + a.table().getId(), null, null), 200);
        assertThat(own.path("table").path("tableId").asText()).isEqualTo(a.table().getId());
        assertThat(own.path("table").path("roomName").asText()).isEqualTo(a.room().getName());
        assertThat(own.has("rooms") || own.has("tables")).isFalse();
        assertThat(data(send("GET", base, null, null), 200).has("table")).isFalse();

        Table moved = table(a.room());
        String route = base + "?tableId=" + moved.getId();
        mongo.updateFirst(query(where("id").is(moved.getId())), Update.update("roomId", legacyId.toHexString()), Table.class);
        assertThat(data(send("GET", route, null, null), 200).path("table").path("roomName").asText())
                .isEqualTo("Legacy room");
        for (String outside : List.of(anotherBranch.getId(), foreignTenantRoom.toHexString(), new ObjectId().toHexString())) {
            mongo.updateFirst(query(where("id").is(moved.getId())), Update.update("roomId", outside), Table.class);
            JsonNode view = data(send("GET", route, null, null), 200).path("table");
            assertThat(view.path("roomId").isNull()).isTrue();
            assertThat(view.path("roomName").isNull()).isTrue();
        }
        error(send("GET", base + "?tableId=" + b.table().getId(), null, null), 404);
    }

    @Test
    void listsOnlyTablesWithValidRoomAndBranchLinks() throws Exception {
        var second = table(anotherBranch);
        Table bad = table(a.room());
        mongo.updateFirst(query(where("id").is(bad.getId())), Update.update("roomId", b.room().getId()), Table.class);
        JsonNode groups = data(send("GET", TABLES, a.owner(), null), 200);
        assertThat(ids(groups)).containsExactlyInAnyOrder(a.room().getId(), anotherBranch.getId());
        for (JsonNode group : groups) {
            assertThat(group.path("numberOfTable").asInt()).isEqualTo(1);
            assertThat(group.path("tables").get(0).path("priority").asDouble()).isZero();
        }
        JsonNode scoped = data(send("GET", TABLES + "?branchId=" + a2.getId(), a.owner(), null), 200);
        assertThat(ids(scoped.get(0).path("tables"))).containsExactly(second.getId());
        assertThat(ids(data(send("GET", TABLES + a.room().getId(), staff, null), 200))).containsExactly(a.table().getId());
        error(send("GET", TABLES + b.room().getId(), a.owner(), null), 404);
        error(send("GET", TABLES + anotherBranch.getId(), manager, null), 404);
        error(send("GET", TABLES + "?branchId=" + a2.getId(), manager, null), 404);
    }

    @Test
    void editsOnlyAllowedTableFieldsAndKeepsCountsWhenMoving() throws Exception {
        String route = TABLES + a.table().getId();
        JsonNode changed = data(send("PUT", route, manager, Map.of("name", "T09", "capacity", 6, "isActive", false,
                "roomId", destination.getId(), "branchId", a2.getId(), "restaurantId", b.id(), "isAvailable", false)), 200);
        assertThat(changed.path("name").asText()).isEqualTo("T09");
        assertThat(changed.path("capacity").asInt()).isEqualTo(6);
        assertThat(changed.path("isActive").asBoolean(true)).isFalse();
        assertThat(changed.path("isAvailable").asBoolean()).isTrue();
        assertThat(raw("tables", changed).getObjectId("roomId")).isEqualTo(new ObjectId(destination.getId()));
        assertCount(a.room(), 0);
        assertCount(destination, 1);
        error(send("PUT", route, a.owner(), Map.of("roomId", anotherBranch.getId())), 409);
        error(send("PUT", TABLES + b.table().getId(), a.owner(), Map.of("name", "Foreign")), 404);
        error(send("PUT", route, a.owner(), Map.of("name", " ")), 400);
        error(send("PUT", route, staff, Map.of("capacity", 3)), 403);
    }

    @Test
    void movesBulkWithinOneBranchAndLeavesDataIntactAfterInvalidRequests() throws Exception {
        Table second = table(a.room());
        rename(second, "Table 2");
        String route = TABLES + "change-room";
        error(send("PUT", route, a.owner(), move(a.room(), a.table(), b.table())), 404);
        error(send("PUT", route, a.owner(), move(b.room(), a.table())), 404);
        error(send("PUT", route, a.owner(), move(anotherBranch, a.table())), 409);
        error(send("PUT", route, a.owner(), Map.of("roomId", destination.getId(),
                "tableIds", List.of(a.table().getId(), new ObjectId().toHexString()))), 404);
        assertThat(mongo.findById(a.table().getId(), Table.class).getRoomId()).isEqualTo(a.room().getId());
        var input = move(destination, a.table(), second, second);
        JsonNode result = data(send("PUT", route, manager, input), 200);
        assertThat(result.path("matchedCount").asInt()).isEqualTo(2);
        assertThat(result.path("modifiedCount").asInt()).isEqualTo(2);
        assertThat(data(send("PUT", route, manager, input), 200).path("modifiedCount").asInt()).isZero();
        assertThat(ids(data(send("GET", TABLES + destination.getId(), a.owner(), null), 200)))
                .containsExactlyInAnyOrder(a.table().getId(), second.getId());
        assertCount(a.room(), 0);
        assertCount(destination, 2);
    }

    @Test
    void handlesAvailabilitySessionsAndProtectsTablesWithActiveOrderItems() throws Exception {
        String route = TABLES + "change-availability";
        Map<String, ?> unavailable = Map.of("tableId", a.table().getId(), "isAvailable", false);
        Map<String, ?> available = Map.of("tableId", a.table().getId(), "isAvailable", true);
        mongo.insert(new Document("_id", new ObjectId()).append("restaurantId", new ObjectId(a.id()))
                .append("branchId", new ObjectId(a.branch().getId()))
                .append("tableId", new ObjectId(a.table().getId())).append("createdAt", new java.util.Date())
                .append("endedAt", null), "guestsessions");
        error(send("PUT", route, a.owner(), Map.of("tableId", a.table().getId(), "isAvailable", "false")), 400);
        error(send("PUT", route, staff, Map.of("tableId", b.table().getId(), "isAvailable", true)), 404);
        assertThat(data(send("PUT", route, staff, unavailable), 200).path("isActive").asBoolean()).isTrue();
        data(send("PUT", route, staff, unavailable), 200);
        var scope = query(where("tableId").is(new ObjectId(a.table().getId())).and("endedAt").isNull());
        assertThat(mongo.count(scope, "guestsessions")).isEqualTo(1);
        Document session = mongo.findOne(scope, Document.class, "guestsessions");
        assertThat(session.getObjectId("restaurantId")).isEqualTo(new ObjectId(a.id()));
        assertThat(session.getBoolean("hasOrder")).isFalse();
        assertThat(data(send("GET", "/api/branches/" + a.branch().getId() + "/table-status/" + a.table().getId(),
                staff, null), 200).path("tableStatus").asText()).isEqualTo(TableStatus.UNAVAILABLE.name());
        ObjectId order = new ObjectId();
        mongo.insert(new Document("_id", order).append("restaurantId", new ObjectId(a.id()))
                .append("branchId", new ObjectId(a.branch().getId())).append("guestSessionId", session.getObjectId("_id")),
                "orders");
        mongo.insert(new Document("orderId", order).append("status", "pending"), "orderitems");
        error(send("PUT", route, staff, available), 409);
        assertThat(mongo.findById(a.table().getId(), Table.class).getIsAvailable()).isFalse();
        mongo.updateFirst(query(where("orderId").is(order)), Update.update("status", "cancelled"), "orderitems");
        assertThat(data(send("PUT", route, staff, available), 200).path("isAvailable").asBoolean()).isTrue();
        assertThat(mongo.count(scope, "guestsessions")).isZero();
        data(send("PUT", TABLES + a.table().getId() + "/deactive", staff, null), 200);
        error(send("PUT", route, staff, unavailable), 409);
    }

    @Test
    void staffReleasesTableWhoseGuestLeftWithoutOrdering() throws Exception {
        String tableId = a.table().getId();
        Map<String, ?> release = Map.of("tableId", tableId, "isAvailable", true);
        var open = query(where("tableId").is(new ObjectId(tableId)).and("endedAt").isNull());
        Table other = table(a.room());
        data(send("PUT", TABLES + "change-availability", staff, Map.of("tableId", other.getId(), "isAvailable", false)), 200);

        // Ban dang giu, khach chua goi mon.
        data(send("PUT", TABLES + "change-availability", staff, Map.of("tableId", tableId, "isAvailable", false)), 200);
        assertThat(mongo.count(open, "guestsessions")).isEqualTo(1);
        assertThat(data(send("PUT", TABLES + "change-availability", staff, release), 200).path("isAvailable").asBoolean()).isTrue();
        assertThat(mongo.count(open, "guestsessions")).isZero();

        // Ban hien trong nhung con phien mo: van dong duoc phien.
        data(send("PUT", TABLES + tableId + "/priority", staff, Map.of("priority", 1)), 200);
        assertThat(mongo.findById(tableId, Table.class).getIsAvailable()).isTrue();
        assertThat(mongo.count(open, "guestsessions")).isEqualTo(1);
        data(send("PUT", TABLES + "change-availability", staff, release), 200);
        assertThat(mongo.count(open, "guestsessions")).isZero();

        // Phien cua ban khac khong bi dung toi.
        assertThat(mongo.count(query(where("tableId").is(new ObjectId(other.getId())).and("endedAt").isNull()),
                "guestsessions")).isEqualTo(1);
    }

    @Test
    void updatesTableStatusIndependentlyAndValidatesAllBulkIds() throws Exception {
        String route = TABLES + a.table().getId();
        mongo.updateFirst(query(where("id").is(a.table().getId())), Update.update("isAvailable", false), Table.class);
        assertThat(data(send("PUT", route + "/deactive", staff, null), 200).path("isActive").asBoolean(true)).isFalse();
        JsonNode enabled = data(send("PUT", route + "/active", staff, null), 200);
        assertThat(enabled.path("isActive").asBoolean()).isTrue();
        assertThat(enabled.path("isAvailable").asBoolean(true)).isFalse();
        String bulk = TABLES + "bulk-deactive";
        error(send("PUT", bulk, a.owner(), Map.of("tableIds", List.of(a.table().getId(), b.table().getId()))), 404);
        error(send("PUT", bulk, a.owner(), Map.of("tableIds", List.of(a.table().getId(), a.table().getId()))), 400);
        assertThat(mongo.findById(a.table().getId(), Table.class).getIsActive()).isTrue();
        Table second = table(destination);
        assertThat(data(send("PUT", bulk, manager, Map.of("tableIds", List.of(a.table().getId(), second.getId()))),
                200).path("modifiedCount").asInt()).isEqualTo(2);
        assertThat(mongo.findById(second.getId(), Table.class).getIsActive()).isFalse();
        assertThat(mongo.findById(b.table().getId(), Table.class).getIsActive()).isTrue();
        data(send("GET", ROOMS + a.branch().getId(), a.owner(), null), 200).forEach(room ->
                assertThat(room.path("numberOfTable").asInt()).isEqualTo(1));
    }

    @Test
    void priorityUsesOneOpenSessionAndAppearsInGroupedResponse() throws Exception {
        String route = TABLES + a.table().getId() + "/priority";
        JsonNode initial = data(send("PUT", route, staff, Map.of("priority", 1)), 200);
        JsonNode changed = data(send("PUT", route, manager, Map.of("priority", 2.5)), 200);
        assertThat(changed.path("id").asText()).isEqualTo(initial.path("id").asText());
        assertThat(changed.path("priority").asDouble()).isEqualTo(2.5);
        assertThat(raw("guestsessions", changed).getObjectId("tableId")).isEqualTo(new ObjectId(a.table().getId()));
        assertThat(mongo.getCollection("tables").find(new Document("_id", new ObjectId(a.table().getId())))
                .first()).doesNotContainKey("priority");
        JsonNode projected = data(send("GET", TABLES, a.owner(), null), 200).get(0).path("tables").get(0);
        assertThat(projected.path("_id").asText()).isEqualTo(a.table().getId());
        assertThat(projected.path("priority").asDouble()).isEqualTo(2.5);
        error(send("PUT", route, staff, Map.of("priority", "2")), 400);
        error(send("PUT", TABLES + b.table().getId() + "/priority", staff, Map.of("priority", 1)), 404);
    }

    @Test
    void jwtRoleAndSubscriptionEnforceTheLegacyPermissions() throws Exception {
        error(send("GET", ROOMS, null, null), 401);
        error(send("GET", TABLES, user(Role.ADMIN, null, null), null), 403);
        error(send("PUT", TABLES + a.table().getId() + "/deactive", user(Role.KDS, a.id(), a.branch().getId()), null), 403);
        error(send("POST", ROOMS, manager, Map.of("name", "Needs branch when assigned to multiple branches")), 400);
        assertThat(data(send("POST", ROOMS, manager, Map.of("name", "Assigned", "branchId", a3.getId())), 200)
                .path("branchId").asText()).isEqualTo(a3.getId());
        User single = user(Role.MANAGER, a.id(), null);
        mongo.updateFirst(query(where("id").is(a3.getId())), new Update().addToSet("managerIds", single.getId()), Branch.class);
        assertThat(data(send("POST", ROOMS, single, Map.of("name", "Default branch")), 200).path("branchId").asText())
                .isEqualTo(a3.getId());
        mongo.updateFirst(query(where("id").is(a.id())), Update.update("subscriptionExpireTime", Instant.EPOCH),
                Restaurant.class);
        error(send("GET", ROOMS, a.owner(), null), 409);
        error(send("GET", TABLES, manager, null), 409);
        data(send("GET", TABLES, staff, null), 200);
    }

    @Test
    void concurrentCreatesAcrossApplicationInstancesKeepTheCountCorrect() throws Exception {
        try (var other = startApp()) {
            List<CompletableFuture<HttpResponse<String>>> writes = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                var instance = i % 2 == 0 ? app : other;
                writes.add(HTTP.sendAsync(request(instance, "POST", TABLES, a.owner(),
                        Map.of("roomId", a.room().getId(), "name", "New " + i, "capacity", 3)),
                        HttpResponse.BodyHandlers.ofString()));
            }
            for (var write : writes) data(write.join(), 201);
        }
        assertCount(a.room(), 7);
    }

    @Test
    void openApiDocumentsAllSeventeenOperationsWithTypedExamples() throws Exception {
        var response = send("GET", "/api-docs", null, null);
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode spec = JSON.readTree(response.body());
        JsonNode paths = spec.path("paths");
        var room = Map.of(ROOMS, List.of("get", "post"), ROOMS + "{id}", List.of("get", "put"),
                ROOMS + "{roomId}/active", List.of("put"),
                ROOMS + "{roomId}/deactive", List.of("put"), ROOMS + "bulk-deactive", List.of("put"));
        var table = Map.of(TABLES, List.of("get", "post"), TABLES + "{id}", List.of("get", "put"),
                TABLES + "change-room", List.of("put"),
                TABLES + "change-availability", List.of("put"), TABLES + "{tableId}/active", List.of("put"),
                TABLES + "{tableId}/deactive", List.of("put"), TABLES + "bulk-deactive", List.of("put"),
                TABLES + "{tableId}/priority", List.of("put"));
        for (var routes : List.of(room, table)) {
            routes.forEach((path, methods) -> methods.forEach(method -> {
                JsonNode operation = paths.path(path).path(method);
                assertThat(operation.path("summary").asText()).isNotBlank();
                assertThat(operation.path("description").asText()).isNotBlank();
                assertThat(operation.path("security").get(0).has("bearerAuth")).isTrue();
                JsonNode responses = operation.path("responses");
                assertThat(responses.has("401")).isTrue();
                assertThat(responses.has("409")).isTrue();
                String status = path.equals(TABLES) && method.equals("post") ? "201" : "200";
                JsonNode media = responses.path(status).path("content").path("application/json");
                assertThat(media.has("schema")).isTrue();
                assertThat(media.has("example") || media.has("examples")).isTrue();
                if (!method.equals("get") && !path.endsWith("/active") && !path.endsWith("/deactive")) {
                    assertThat(operation.path("requestBody").path("content").path("application/json").has("schema"))
                            .as(method + " " + path).isTrue();
                }
            }));
        }
        var schemas = spec.path("components").path("schemas");
        assertThat(schemas.path("CreateRoomRequest").path("properties").has("branchId")).isTrue();
        assertThat(schemas.path("CreateTableRequest").path("properties").has("roomId")).isTrue();
        assertThat(schemas.path("BulkDeactivateRoomsRequest").path("properties").has("roomIds")).isTrue();
        assertThat(schemas.path("BulkDeactivateTablesRequest").path("properties").has("tableIds")).isTrue();
        assertThat(schemas.path("TableResponse").path("properties").has("priority")).isTrue();
        assertThat(schemas.path("TableResponse").path("properties").has("_id")).isTrue();
        assertThat(schemas.path("RoomGroup").path("properties").path("tables").path("items").path("$ref").asText())
                .isEqualTo("#/components/schemas/TableResponse");
    }

    /** BR2-14, BR2-15 (T202). */
    @Test
    void importsRoomsAndTablesTogetherIntoTheVerifiedBranch() throws Exception {
        JsonNode created = data(send("POST", ROOMS + "import", a.owner(), importOf(a2.getId(),
                area(" Sân vườn ", "B1", "B2"), area("Tầng 2", "B1"))), 200);
        assertThat(created).extracting(room -> room.path("name").asText()).containsExactly("Sân vườn", "Tầng 2");
        assertThat(created).extracting(room -> room.path("numberOfTable").asInt()).containsExactly(2, 1);
        var tables = mongo.find(query(where("branchId").is(a2.getId()).and("roomId").in(ids(created))), Table.class);
        assertThat(tables).hasSize(3).allSatisfy(table -> {
            assertThat(table.getRestaurantId()).isEqualTo(a.id());
            assertThat(table.getCapacity()).isEqualTo(4);
        });
        assertThat(audits(a2, "ROOM_TABLES_IMPORTED")).hasSize(1);
    }

    /** BR2-14, BR2-19 (T202, T203): payload sai thi khong tao ban ghi nao. */
    @Test
    void rejectsTheWholeImportBeforeCreatingAnything() throws Exception {
        String route = ROOMS + "import";
        String branch = a.branch().getId();
        var tenant = query(where("restaurantId").is(a.id()));
        long rooms = mongo.count(tenant, Room.class);
        long tables = mongo.count(tenant, Table.class);

        error(send("POST", route, a.owner(), importOf(b.branch().getId(), area("Mới", "B1"))), 404);
        error(send("POST", route, manager, importOf(a2.getId(), area("Mới", "B1"))), 404);
        error(send("POST", route, staff, importOf(branch, area("Mới", "B1"))), 403);
        error(send("POST", route, a.owner(), importOf(branch, area("Mới", "B1"), area("mới ", "B2"))), 400);
        error(send("POST", route, a.owner(), importOf(branch, area("Mới", "B1", "b1 "))), 400);
        error(send("POST", route, a.owner(), importOf(branch, area("Mới", "B1"), area("ROOM", "B2"))), 400);
        for (Object capacity : List.of(0, -1, 2.5, "4")) {
            error(send("POST", route, a.owner(), importOf(branch, Map.of("name", "Mới", "tables",
                    List.of(Map.of("name", "B1", "capacity", capacity))))), 400);
        }
        error(send("POST", route, a.owner(), importOf(branch, areas(51, 1))), 400);
        error(send("POST", route, a.owner(), importOf(branch, areas(1, 101))), 400);
        error(send("POST", route, a.owner(), importOf(branch, areas(6, 90))), 400);

        assertThat(mongo.count(tenant, Room.class)).isEqualTo(rooms);
        assertThat(mongo.count(tenant, Table.class)).isEqualTo(tables);
    }

    /** BR2-17 (T203). */
    @Test
    void rejectsDuplicateTableNamesInARoomWhenCreatingRenamingAndMoving() throws Exception {
        error(send("POST", TABLES, a.owner(), Map.of("roomId", a.room().getId(), "name", " tABLE ", "capacity", 2)), 400);
        Table second = table(a.room());
        rename(second, "Bàn 2");
        error(send("PUT", TABLES + second.getId(), a.owner(), Map.of("name", "TABLE")), 400);
        data(send("PUT", TABLES + second.getId(), a.owner(), Map.of("name", "BÀN 2")), 200);

        Table elsewhere = table(destination);
        error(send("PUT", TABLES + elsewhere.getId(), a.owner(), Map.of("roomId", a.room().getId())), 400);
        error(send("PUT", TABLES + "change-room", a.owner(), move(destination, a.table())), 400);
        assertThat(mongo.findById(a.table().getId(), Table.class).getRoomId()).isEqualTo(a.room().getId());
        assertThat(mongo.findById(elsewhere.getId(), Table.class).getRoomId()).isEqualTo(destination.getId());
    }

    /** BR2-19 (T203). */
    @Test
    void rejectsDuplicateRoomNamesInABranchWhenCreatingAndRenaming() throws Exception {
        mongo.updateFirst(query(where("id").is(a.room().getId())), Update.update("name", "Sân vườn"), Room.class);
        error(send("POST", ROOMS, a.owner(), Map.of("branchId", a.branch().getId(), "name", " SÂN VƯỜN ")), 400);
        error(send("PUT", ROOMS + destination.getId(), a.owner(), Map.of("name", "sân vườn")), 400);
        assertThat(mongo.findById(destination.getId(), Room.class).getName()).isEqualTo("Room");
        data(send("POST", ROOMS, a.owner(), Map.of("branchId", a2.getId(), "name", "Sân vườn")), 200);
    }

    /** BR2-18 (T204). */
    @Test
    void auditsOnlyTheOpeningHoursThatReallyChanged() throws Exception {
        String route = "/api/branches/" + a.branch().getId();
        for (int i = 0; i < 2; i++) {
            data(send("PUT", route, a.owner(), Map.of("openningHours", List.of(monday("08:00")))), 200);
        }
        assertThat(audits(a.branch(), "BRANCH_HOURS_UPDATED")).singleElement().satisfies(log -> {
            assertThat(log.getActorId()).isEqualTo(a.owner().getId());
            assertThat(log.getChanges()).singleElement().satisfies(change -> {
                assertThat(change.get("before")).isEqualTo("Không phục vụ");
                assertThat(change.get("after")).isEqualTo("08:00–21:00");
            });
        });

        data(send("PUT", route, manager, Map.of("openningHours", List.of(monday("09:00")))), 200);
        assertThat(audits(a.branch(), "BRANCH_HOURS_UPDATED")).extracting(AuditLog::getActorId)
                .containsExactlyInAnyOrder(a.owner().getId(), manager.getId());
        assertThat(audits(a2, "BRANCH_HOURS_UPDATED")).isEmpty();
    }

    /** BR2-21 (T204). */
    @Test
    void auditsRoomTableAndBankChangesWithoutNoOpsOrSecrets() throws Exception {
        for (int i = 0; i < 2; i++) {
            data(send("PUT", ROOMS + a.room().getId(), manager, Map.of("name", "Sảnh chính")), 200);
            data(send("PUT", TABLES + a.table().getId(), manager, Map.of("capacity", 8)), 200);
        }
        assertThat(audits(a.branch(), "ROOM_RENAMED")).singleElement().satisfies(log -> {
            assertThat(log.getActorId()).isEqualTo(manager.getId());
            assertThat(log.getBefore()).containsEntry("Tên khu vực", "Room");
            assertThat(log.getAfter()).containsEntry("Tên khu vực", "Sảnh chính");
        });
        assertThat(audits(a.branch(), "TABLE_UPDATED")).singleElement()
                .satisfies(log -> assertThat(log.getAfter()).containsEntry("Sức chứa", 8));

        data(send("PUT", "/api/branches/" + a.branch().getId() + "/bank-account", a.owner(), Map.of("bankName", "Bank A",
                "accountName", "DineAura", "accountNumber", "0123456789", "bankPin", "970422")), 200);
        assertThat(audits(a.branch(), "BRANCH_BANK_ACCOUNT_UPDATED")).singleElement().satisfies(log ->
                assertThat(log.getBefore() + " " + log.getAfter() + " " + log.getChanges())
                        .contains("6789").doesNotContain("0123456789").doesNotContain("970422"));
    }

    private static Map<String, ?> monday(String open) {
        return Map.of("dayOfWeek", "Monday", "openTime", open, "closeTime", "21:00");
    }

    private static void rename(Table table, String name) {
        mongo.updateFirst(query(where("id").is(table.getId())), Update.update("name", name), Table.class);
    }

    private static List<AuditLog> audits(Branch branch, String action) {
        return mongo.find(query(where("branchId").is(branch.getId()).and("action").is(action)), AuditLog.class);
    }

    private static Map<String, Object> area(String name, String... tables) {
        return Map.of("name", name, "tables", Arrays.stream(tables)
                .map(table -> Map.of("name", table, "capacity", 4)).toList());
    }

    private static List<Map<String, Object>> areas(int count, int tablesEach) {
        String[] tables = IntStream.range(0, tablesEach).mapToObj(i -> "B" + i).toArray(String[]::new);
        return IntStream.range(0, count).mapToObj(i -> area("Khu " + i, tables)).toList();
    }

    @SafeVarargs
    private static Map<String, Object> importOf(String branchId, Map<String, Object>... areas) {
        return importOf(branchId, List.of(areas));
    }

    private static Map<String, Object> importOf(String branchId, List<Map<String, Object>> areas) {
        return Map.of("branchId", branchId, "areas", areas);
    }

    private record Tenant(String id, User owner, Branch branch, Room room, Table table) {}

    private static Tenant tenant() {
        String id = new ObjectId().toHexString();
        User owner = user(Role.OWNER, id, null);
        ObjectId plan = new ObjectId();
        mongo.insert(new Document("_id", plan).append("allowedRightKeys", List.of("manage_branch", "manage_room", "manage_table")),
                "subscriptions");
        Restaurant restaurant = new Restaurant();
        restaurant.setId(id);
        restaurant.setOwnerId(owner.getId());
        restaurant.setName("Restaurant " + id);
        restaurant.setSubscriptionId(plan.toHexString());
        restaurant.setSubscriptionExpireTime(Instant.now().plusSeconds(3600));
        mongo.insert(restaurant);
        Branch branch = branch(id);
        Room room = room(branch);
        return new Tenant(id, owner, branch, room, table(room));
    }

    private static User user(Role role, String restaurantId, String branchId) {
        User user = new User();
        user.setName(role.name());
        user.setEmail(new ObjectId().toHexString() + "@example.test");
        user.setRole(role);
        user.setRestaurantId(restaurantId);
        user.setBranchId(branchId);
        return mongo.insert(user);
    }

    private static Branch branch(String restaurantId, User... managers) {
        Branch branch = new Branch();
        branch.setName("Branch");
        branch.setRestaurantId(restaurantId);
        branch.setManagerIds(Arrays.stream(managers).map(User::getId).toList());
        return mongo.insert(branch);
    }

    private static Room room(Branch branch) {
        Room room = new Room();
        room.setName("Room");
        room.setRestaurantId(branch.getRestaurantId());
        room.setBranchId(branch.getId());
        return mongo.insert(room);
    }

    private static Table table(Room room) {
        Table table = new Table();
        table.setName("Table");
        table.setCapacity(4);
        table.setRestaurantId(room.getRestaurantId());
        table.setBranchId(room.getBranchId());
        table.setRoomId(room.getId());
        return mongo.insert(table);
    }

    private static Map<String, Object> move(Room room, Table... tables) {
        return Map.of("roomId", room.getId(), "tableIds", Arrays.stream(tables).map(Table::getId).toList());
    }

    private static void assertCount(Room room, int count) {
        assertThat(mongo.findById(room.getId(), Room.class).getNumberOfTable()).isEqualTo(count);
    }

    private static Document raw(String collection, JsonNode response) {
        return mongo.getCollection(collection).find(new Document("_id", new ObjectId(response.path("id").asText()))).first();
    }

    private static List<String> ids(JsonNode values) {
        List<String> ids = new ArrayList<>();
        values.forEach(value -> ids.add(value.path("id").asText()));
        return ids;
    }

    private static HttpRequest request(ServletWebServerApplicationContext instance, String method,
                                       String path, User user, Map<String, ?> payload) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + instance.getWebServer().getPort() + path))
                .timeout(Duration.ofSeconds(25));
        if (user != null) builder.header("Authorization", "Bearer " + jwt.accessToken(user));
        if (payload != null) builder.header("Content-Type", "application/json");
        return builder.method(method, payload == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(payload))).build();
    }

    private static HttpResponse<String> send(String method, String path, User user, Map<String, ?> payload) throws Exception {
        return HTTP.send(request(app, method, path, user, payload), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode data(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.path("code").asInt()).isEqualTo(status);
        assertThat(body.path("success").asBoolean()).isTrue();
        return body.path("data");
    }

    private static void error(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.path("code").asInt()).isEqualTo(status);
        assertThat(body.path("errorCode").asText()).isNotBlank();
    }
}
