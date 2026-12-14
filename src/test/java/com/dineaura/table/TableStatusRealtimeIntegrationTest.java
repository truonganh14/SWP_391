package com.dineaura.table;

import com.dineaura.DineauraApplication;
import com.dineaura.branch.Branch;
import com.dineaura.realtime.TableStatusEventPublisher;
import com.dineaura.realtime.TableStatusRealtimeConfig;
import com.dineaura.realtime.TableStatusSubscriptionRegistry;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.security.JwtService;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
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
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class TableStatusRealtimeIntegrationTest {
    private static final String DATABASE = "dineaura_table_status_realtime_test";
    private static final String SIGNING_KEY = "dineaura-realtime-table-status-integration-signing-key";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path data;
    private static Process mongod;
    private static ServletWebServerApplicationContext app;
    private static MongoTemplate mongo;
    private static JwtService jwt;
    private static TableStatusService tableStatusService;
    private static TableStatusSubscriptionRegistry subscriptionRegistry;
    private static int mongoPort;
    private static int appPort;

    private Tenant a;
    private Tenant b;
    private Branch aOtherBranch;
    private Room aSecondRoom;
    private User managerA;
    private User staffA;
    private User kdsA;

    @BeforeAll
    static void start() throws Exception {
        try (var socket = new ServerSocket(0)) {
            mongoPort = socket.getLocalPort();
        }
        mongod = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(mongoPort))
                .redirectErrorStream(true).redirectOutput(data.resolve("mongod.log").toFile()).start();
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.address=127.0.0.1", "--server.port=0",
                        "--app.jwt.secret=" + SIGNING_KEY,
                        "--app.cors.allowed-origins=http://localhost:3001",
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + mongoPort + "/" + DATABASE);
        appPort = app.getWebServer().getPort();
        mongo = app.getBean(MongoTemplate.class);
        assertThat(mongo.getDb().getName()).isEqualTo(DATABASE);
        mongo.executeCommand(new Document("ping", 1));
        jwt = app.getBean(JwtService.class);
        tableStatusService = app.getBean(TableStatusService.class);
        subscriptionRegistry = app.getBean(TableStatusSubscriptionRegistry.class);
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
        a = provisionTenant("Tenant A");
        b = provisionTenant("Tenant B");
        aOtherBranch = createBranch(a.restaurantId(), "Branch A2");
        aSecondRoom = createRoom(a.restaurantId(), a.branch().getId(), "Garden");
        managerA = createUser(Role.MANAGER, a.restaurantId(), null);
        staffA = createUser(Role.STAFF, a.restaurantId(), a.branch().getId());
        kdsA = createUser(Role.KDS, a.restaurantId(), a.branch().getId());
        mongo.updateFirst(query(where("id").is(a.branch().getId())),
                new Update().addToSet("managerIds", managerA.getId()), Branch.class);
    }

    @Test
    void snapshotAndSingleTableApisEnforceTenantAndRoleIsolation() throws Exception {
        String path = "/api/branches/" + a.branch().getId() + "/table-status";

        // Owner, assigned Manager, assigned Staff, assigned KDS all succeed
        for (User actor : List.of(a.owner(), managerA, staffA, kdsA)) {
            JsonNode snap = getJson(path, actor, 200).path("data");
            assertThat(snap.path("branchId").asText()).isEqualTo(a.branch().getId());
            assertThat(snap.path("summary").path("totalTables").asInt()).isEqualTo(1);
            assertThat(snap.path("summary").path("available").asInt()).isEqualTo(1);
            assertThat(snap.toString()).doesNotContain("guestToken");
        }

        // Single table status lookup
        JsonNode single = getJson(path + "/" + a.table().getId(), a.owner(), 200).path("data");
        assertThat(single.path("tableId").asText()).isEqualTo(a.table().getId());
        assertThat(single.path("tableStatus").asText()).isEqualTo("AVAILABLE");

        // Unassigned Manager, cross-tenant Owner, missing branch -> 404; invalid ID -> 400
        getJson("/api/branches/" + aOtherBranch.getId() + "/table-status", managerA, 404);
        getJson(path, b.owner(), 404);
        getJson("/api/branches/" + new ObjectId().toHexString() + "/table-status", a.owner(), 404);
        getJson("/api/branches/not-an-object-id/table-status", a.owner(), 400);
    }

    @Test
    void deliversRealtimeEventsAcrossStompWithOrderingTenantIsolationAndReconnectReconciliation() throws Exception {
        WebSocketStompClient client1 = stompClient();
        WebSocketStompClient client2 = stompClient();
        WebSocketStompClient otherTenantClient = stompClient();

        // Invalid JWT fails CONNECT
        assertThatThrownBy(() -> connect(client1, "invalid-jwt"))
                .isInstanceOfAny(ExecutionException.class, RuntimeException.class);

        StompSession ownerSession = connect(client1, jwt.accessToken(a.owner()));
        StompSession managerSession = connect(client2, jwt.accessToken(managerA));
        StompSession tenantBSession = connect(otherTenantClient, jwt.accessToken(b.owner()));
        try {
            BlockingQueue<TableStatusEvent> ownerEvents = subscribe(ownerSession, a.branch().getId());
            BlockingQueue<TableStatusEvent> managerEvents = subscribe(managerSession, a.branch().getId());
            BlockingQueue<TableStatusEvent> tenantBEvents = subscribe(tenantBSession, b.branch().getId());

            // Wait briefly for STOMP SUBSCRIBE frames to register
            waitUntil(() -> subscriptionRegistry.activeSubscribersForBranch(a.branch().getId()) == 2L);

            // Cross-tenant subscribe attempt receives STOMP ERROR / disconnect and no events
            CountDownLatch errorLatch = new CountDownLatch(1);
            StompSession unauthorizedSession = connectWithErrorLatch(stompClient(), jwt.accessToken(b.owner()), errorLatch);
            unauthorizedSession.subscribe(TableStatusEventPublisher.branchTopic(a.branch().getId()), new StompFrameHandler() {
                @Override public Type getPayloadType(StompHeaders headers) { return TableStatusEvent.class; }
                @Override public void handleFrame(StompHeaders headers, Object payload) {}
            });
            assertThat(errorLatch.await(3, TimeUnit.SECONDS)).isTrue();

            // 1. Opening a guest session holds the table but does not mark it OCCUPIED before an order.
            tableStatusService.openGuestSessionForTable(a.restaurantId(), a.branch().getId(), a.table().getId());
            TableStatusEvent ownerOccupied = ownerEvents.poll(4, TimeUnit.SECONDS);
            TableStatusEvent managerOccupied = managerEvents.poll(4, TimeUnit.SECONDS);
            assertThat(ownerOccupied).isNotNull();
            assertThat(managerOccupied).isNotNull();
            assertThat(ownerOccupied.eventId()).isEqualTo(managerOccupied.eventId());
            assertThat(ownerOccupied.eventType()).isEqualTo(TableStatusEventType.TABLE_STATUS_CHANGED);
            assertThat(ownerOccupied.tableStatus()).isEqualTo(TableStatus.UNAVAILABLE);
            assertThat(ownerOccupied.guestSessionId()).isNotBlank();
            assertThat(ownerOccupied.version()).isEqualTo(1L);
            assertThat(tenantBEvents.poll(300, TimeUnit.MILLISECONDS)).isNull();

            // 2. Active order item blocks release -> 409 NOT_PAYMENT_YET and ZERO events emitted
            ObjectId orderId = new ObjectId();
            mongo.getCollection("orders").insertOne(new Document("_id", orderId)
                    .append("restaurantId", new ObjectId(a.restaurantId()))
                    .append("branchId", new ObjectId(a.branch().getId()))
                    .append("guestSessionId", new ObjectId(ownerOccupied.guestSessionId())));
            mongo.getCollection("orderitems").insertOne(new Document("_id", new ObjectId())
                    .append("orderId", orderId).append("status", "pending"));
            assertThatThrownBy(() -> tableStatusService.closeGuestSessionForTable(
                    a.restaurantId(), a.branch().getId(), a.table().getId(),
                    ownerOccupied.guestSessionId(), TableStatusTrigger.GUEST_SESSION_CLOSED))
                    .hasMessageContaining("active order items");
            assertThat(ownerEvents.poll(300, TimeUnit.MILLISECONDS)).isNull();

            // Cancel order item -> PaymentSucceeded closes session and emits TABLE_AVAILABLE with version 2
            mongo.getCollection("orderitems").updateMany(new Document("orderId", orderId),
                    new Document("$set", new Document("status", "cancelled")));
            tableStatusService.onPaymentSucceeded(new TableStatusService.PaymentSucceededContract(
                    new ObjectId().toHexString(), a.restaurantId(), a.branch().getId(),
                    a.table().getId(), ownerOccupied.guestSessionId(), Instant.now()));
            TableStatusEvent available = ownerEvents.poll(4, TimeUnit.SECONDS);
            assertThat(available).isNotNull();
            assertThat(available.eventType()).isEqualTo(TableStatusEventType.TABLE_AVAILABLE);
            assertThat(available.tableStatus()).isEqualTo(TableStatus.AVAILABLE);
            assertThat(available.version()).isGreaterThan(ownerOccupied.version());
            assertThat(available.eventId()).isNotEqualTo(ownerOccupied.eventId());

            // 3. Deactivate -> TABLE_DISABLED, no-op deactivate -> ZERO events, Activate -> TABLE_ENABLED
            putJson("/api/tables/" + a.table().getId() + "/deactive", a.owner(), null, 200);
            TableStatusEvent disabled = ownerEvents.poll(4, TimeUnit.SECONDS);
            assertThat(disabled).isNotNull();
            assertThat(disabled.eventType()).isEqualTo(TableStatusEventType.TABLE_DISABLED);
            assertThat(disabled.tableStatus()).isEqualTo(TableStatus.DISABLED);

            putJson("/api/tables/" + a.table().getId() + "/deactive", a.owner(), null, 200);
            assertThat(ownerEvents.poll(300, TimeUnit.MILLISECONDS)).isNull();

            putJson("/api/tables/" + a.table().getId() + "/active", a.owner(), null, 200);
            TableStatusEvent enabled = ownerEvents.poll(4, TimeUnit.SECONDS);
            assertThat(enabled).isNotNull();
            assertThat(enabled.eventType()).isEqualTo(TableStatusEventType.TABLE_ENABLED);
            assertThat(enabled.tableStatus()).isEqualTo(TableStatus.AVAILABLE);

            // 4. Move room -> TABLE_STATUS_CHANGED (trigger = TABLE_MOVED)
            putJson("/api/tables/change-room", a.owner(), Map.of(
                    "roomId", aSecondRoom.getId(), "tableIds", List.of(a.table().getId())), 200);
            TableStatusEvent moved = ownerEvents.poll(4, TimeUnit.SECONDS);
            assertThat(moved).isNotNull();
            assertThat(moved.roomId()).isEqualTo(aSecondRoom.getId());
            assertThat(moved.trigger()).isEqualTo(TableStatusTrigger.TABLE_MOVED);

            // 5. Disconnect, mutate while offline, reconnect & reconcile via Snapshot API
            ownerSession.disconnect();
            waitUntil(() -> subscriptionRegistry.activeSubscribersForBranch(a.branch().getId()) == 1L);
            postJson("/api/tables/", a.owner(), Map.of(
                    "branchId", a.branch().getId(), "roomId", aSecondRoom.getId(), "name", "T02", "capacity", 6), 201);

            StompSession reconnected = connect(stompClient(), jwt.accessToken(a.owner()));
            try {
                subscribe(reconnected, a.branch().getId());
                JsonNode reconciled = getJson("/api/branches/" + a.branch().getId() + "/table-status", a.owner(), 200).path("data");
                assertThat(reconciled.path("summary").path("totalTables").asInt()).isEqualTo(2);
                assertThat(reconciled.path("branchRevision").asLong()).isGreaterThan(moved.branchRevision());
            } finally {
                reconnected.disconnect();
            }
        } finally {
            if (ownerSession.isConnected()) ownerSession.disconnect();
            if (managerSession.isConnected()) managerSession.disconnect();
            if (tenantBSession.isConnected()) tenantBSession.disconnect();
        }
    }

    @Test
    void concurrentQrScansCreateOneOpenGuestSessionWithoutMarkingTableOccupied() throws Exception {
        WebSocketStompClient client = stompClient();
        StompSession session = connect(client, jwt.accessToken(a.owner()));
        try {
            BlockingQueue<TableStatusEvent> events = subscribe(session, a.branch().getId());
            waitUntil(() -> subscriptionRegistry.activeSubscribersForBranch(a.branch().getId()) >= 1L);

            CompletableFuture<TableStatusService.GuestSessionTransitionResult> first = CompletableFuture.supplyAsync(() ->
                    tableStatusService.openGuestSessionForTable(a.restaurantId(), a.branch().getId(), a.table().getId()));
            CompletableFuture<TableStatusService.GuestSessionTransitionResult> second = CompletableFuture.supplyAsync(() ->
                    tableStatusService.openGuestSessionForTable(a.restaurantId(), a.branch().getId(), a.table().getId()));

            var r1 = first.get(5, TimeUnit.SECONDS);
            var r2 = second.get(5, TimeUnit.SECONDS);

            assertThat(r1.tableStatus().guestSessionId()).isNotBlank().isEqualTo(r2.tableStatus().guestSessionId());
            assertThat(r1.statusChanged() ^ r2.statusChanged()).isTrue();
            long openCount = mongo.getCollection("guestsessions").countDocuments(new Document("tableId", new ObjectId(a.table().getId()))
                    .append("endedAt", null));
            assertThat(openCount).isEqualTo(1L);

            TableStatusEvent onlyEvent = events.poll(4, TimeUnit.SECONDS);
            assertThat(onlyEvent).isNotNull();
            assertThat(onlyEvent.eventType()).isEqualTo(TableStatusEventType.TABLE_STATUS_CHANGED);
            assertThat(onlyEvent.tableStatus()).isEqualTo(TableStatus.UNAVAILABLE);
            assertThat(events.poll(400, TimeUnit.MILLISECONDS)).isNull();
        } finally {
            if (session.isConnected()) session.disconnect();
        }
    }

    private WebSocketStompClient stompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(JSON);
        client.setMessageConverter(converter);
        return client;
    }

    private StompSession connect(WebSocketStompClient client, String token) throws Exception {
        return connectWithErrorLatch(client, token, new CountDownLatch(1));
    }

    private StompSession connectWithErrorLatch(WebSocketStompClient client, String token, CountDownLatch errorLatch) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token);
        String url = "ws://127.0.0.1:" + appPort + TableStatusRealtimeConfig.WS_ENDPOINT;
        return client.connectAsync(url, new WebSocketHttpHeaders(), connectHeaders, new StompSessionHandlerAdapter() {
            @Override
            public void handleException(StompSession session, StompCommand command, StompHeaders headers, byte[] payload, Throwable exception) {
                errorLatch.countDown();
            }

            @Override
            public void handleTransportError(StompSession session, Throwable exception) {
                errorLatch.countDown();
            }
        }).get(5, TimeUnit.SECONDS);
    }

    private BlockingQueue<TableStatusEvent> subscribe(StompSession session, String branchId) {
        BlockingQueue<TableStatusEvent> queue = new LinkedBlockingQueue<>();
        session.subscribe(TableStatusEventPublisher.branchTopic(branchId), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return TableStatusEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                queue.offer((TableStatusEvent) payload);
            }
        });
        return queue;
    }

    private void waitUntil(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            Thread.sleep(25);
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }

    private JsonNode getJson(String path, User actor, int expectedStatus) throws Exception {
        return send("GET", path, actor, null, expectedStatus);
    }

    private JsonNode postJson(String path, User actor, Object body, int expectedStatus) throws Exception {
        return send("POST", path, actor, body, expectedStatus);
    }

    private JsonNode putJson(String path, User actor, Object body, int expectedStatus) throws Exception {
        return send("PUT", path, actor, body, expectedStatus);
    }

    private JsonNode send(String method, String path, User actor, Object body, int expectedStatus) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + appPort + path))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + jwt.accessToken(actor));
        if (body != null) {
            req.header("Content-Type", "application/json");
            req.method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } else {
            req.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> response = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(method + " " + path + " -> " + response.body()).isEqualTo(expectedStatus);
        return JSON.readTree(response.body());
    }

    private Tenant provisionTenant(String label) {
        String subId = new ObjectId().toHexString();
        mongo.getCollection("subscriptions").insertOne(new Document("_id", new ObjectId(subId))
                .append("name", "Starter")
                .append("numberOfBranch", 5)
                .append("allowedRightKeys", List.of("manage_branch", "manage_room", "manage_table")));
        User owner = createUser(Role.OWNER, null, null);
        Restaurant r = new Restaurant();
        r.setName(label);
        r.setSlug(label.toLowerCase().replace(' ', '-') + "-" + new ObjectId().toHexString().substring(18));
        r.setOwnerId(owner.getId());
        r.setSubscriptionId(subId);
        r.setSubscriptionExpireTime(Instant.now().plus(Duration.ofDays(30)));
        r = mongo.insert(r);
        mongo.updateFirst(query(where("id").is(owner.getId())), Update.update("restaurantId", r.getId()), User.class);
        owner.setRestaurantId(r.getId());

        Branch branch = createBranch(r.getId(), label + " Branch 1");
        Room room = createRoom(r.getId(), branch.getId(), "Main Hall");
        Table table = new Table();
        table.setRestaurantId(r.getId());
        table.setBranchId(branch.getId());
        table.setRoomId(room.getId());
        table.setName("T01");
        table.setCapacity(4);
        table.setIsActive(true);
        table.setIsAvailable(true);
        table = mongo.insert(table);
        return new Tenant(owner, r.getId(), branch, room, table);
    }

    private User createUser(Role role, String restaurantId, String branchId) {
        User u = new User();
        u.setEmail(role.name().toLowerCase() + "-" + new ObjectId().toHexString() + "@test.dineaura.vn");
        u.setName(role.name());
        u.setRole(role);
        u.setStatus(User.STATUS_ACTIVE);
        u.setRestaurantId(restaurantId);
        u.setBranchId(branchId);
        return mongo.insert(u);
    }

    private Branch createBranch(String restaurantId, String name) {
        Branch b = new Branch();
        b.setRestaurantId(restaurantId);
        b.setName(name);
        b.setIsActive(true);
        b.setIsDeleted(false);
        return mongo.insert(b);
    }

    private Room createRoom(String restaurantId, String branchId, String name) {
        Room r = new Room();
        r.setRestaurantId(restaurantId);
        r.setBranchId(branchId);
        r.setName(name);
        r.setIsActive(true);
        r.setNumberOfTable(1);
        return mongo.insert(r);
    }

    private record Tenant(User owner, String restaurantId, Branch branch, Room room, Table table) {}
}
