package com.dineaura;

import com.dineaura.branch.Branch;
import com.dineaura.branch.DayOfWeek;
import com.dineaura.branch.OpeningHour;
import com.dineaura.common.BankAccount;
import com.dineaura.common.BaseDocument;
import com.dineaura.restaurant.DefaultBankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.restaurant.WaitForSubscription;
import com.dineaura.room.Room;
import com.dineaura.table.Table;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Updates.set;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class RestaurantModelMappingTest {
    private static final String TEST_DATABASE = "dineaura_model_test";
    private static final String BANK_TOKEN = "test-casso-token";

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path mongoData;
    private static Process mongod;
    private static ConfigurableApplicationContext application;
    private static MongoTemplate mongo;
    private static ObjectMapper json;

    @BeforeAll
    static void startIsolatedMongo() throws Exception {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        mongod = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", mongoData.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(port))
                .redirectErrorStream(true)
                .redirectOutput(mongoData.resolve("mongod.log").toFile())
                .start();
        application = new SpringApplicationBuilder(DineauraApplication.class)
                .run("--server.port=0", "--server.address=127.0.0.1",
                        "--spring.data.mongodb.uri=mongodb://127.0.0.1:" + port + "/" + TEST_DATABASE);
        mongo = application.getBean(MongoTemplate.class);
        json = application.getBean(ObjectMapper.class);
        assertThat(mongo.getDb().getName()).isEqualTo(TEST_DATABASE);
        assertThat(mongod.isAlive()).as("mongod process (see %s)", mongoData.resolve("mongod.log")).isTrue();
        mongo.executeCommand(new Document("ping", 1));
    }

    @AfterAll
    static void stopIsolatedMongo() throws InterruptedException {
        try {
            if (application != null) {
                application.close();
            }
        } finally {
            if (mongod != null && mongod.isAlive()) {
                mongod.destroyForcibly();
                assertThat(mongod.waitFor(10, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    @Test
    void restaurantUsesExactFieldNamesAndRoundTripsDates() {
        var restaurant = restaurant();
        var subscription = new WaitForSubscription();
        subscription.setId(id());
        subscription.setNumberOfMonths(6);
        restaurant.setWaitForSubscription(subscription);
        restaurant.setSubscriptionId(id());
        restaurant.setSubscriptionExpireTime(Instant.parse("2027-06-01T00:00:00Z"));
        restaurant.setSubscriptionPurchasedDate(Instant.parse("2026-12-01T00:00:00Z"));
        restaurant.setDefaultBankAccount(bankAccount(new DefaultBankAccount()));
        restaurant.setStatus(RestaurantStatus.inactive);
        restaurant.setNumberOfBranches(3);

        Document raw = insertAndRead(restaurant, "restaurants");
        assertThat(raw.keySet()).containsExactlyInAnyOrder("_id", "name", "slug", "logoLink", "ownerId",
                "waitForSubscription", "subscriptionId", "subscriptionExpireTime", "subscriptionPurchasedDate",
                "defaultBankAccount", "status", "settings", "usedTrial", "numberOfBranches", "createdAt", "updatedAt");
        assertThat(raw.getString("status")).isEqualTo("inactive");
        assertThat(raw.getInteger("numberOfBranches")).isEqualTo(3);
        assertThat(raw.getDate("subscriptionExpireTime").toInstant()).isEqualTo(restaurant.getSubscriptionExpireTime());
        assertThat(raw.getDate("subscriptionPurchasedDate").toInstant()).isEqualTo(restaurant.getSubscriptionPurchasedDate());

        Restaurant restored = mongo.findById(restaurant.getId(), Restaurant.class);
        assertThat(restored).usingRecursiveComparison().ignoringFields("createdAt", "updatedAt").isEqualTo(restaurant);
    }

    @Test
    void branchStoresObjectIdManagersAndEmbeddedOpeningHours() {
        var branch = branch(id());
        branch.setCustomBankAccount(bankAccount(new BankAccount()));
        branch.setOpenningHours(List.of(openingHour()));
        Document raw = insertAndRead(branch, "branches");

        assertThat(raw.keySet()).containsExactlyInAnyOrder("_id", "restaurantId", "managerIds", "name", "address",
                "phone", "customBankAccount", "openningHours", "isActive", "isDeleted", "isSeed", "autoAssignNewMenuItems",
                "createdAt", "updatedAt");
        assertThat(raw.getList("managerIds", ObjectId.class))
                .containsExactlyElementsOf(branch.getManagerIds().stream().map(ObjectId::new).toList());
        assertThat(raw.getList("openningHours", Document.class))
                .containsExactly(new Document("dayOfWeek", "Monday").append("openTime", "08:00").append("closeTime", "22:00"));
        assertBankAccount(raw.get("customBankAccount", Document.class));
        assertThat(mongo.findById(branch.getId(), Branch.class)).usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt").isEqualTo(branch);
    }

    @Test
    void roomRoundTripsItsReferencesAndTableCount() {
        var room = room(id(), id());
        Document raw = insertAndRead(room, "rooms");
        assertThat(raw.keySet()).containsExactlyInAnyOrder("_id", "restaurantId", "branchId", "name",
                "numberOfTable", "isActive", "isSeed", "createdAt", "updatedAt");
        assertThat(raw.getObjectId("restaurantId").toHexString()).isEqualTo(room.getRestaurantId());
        assertThat(raw.getObjectId("branchId").toHexString()).isEqualTo(room.getBranchId());
        assertThat(raw.getInteger("numberOfTable")).isEqualTo(5);
        Room restored = mongo.findById(room.getId(), Room.class);
        assertThat(restored).usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt").isEqualTo(room);
        JsonNode roomJson = json.valueToTree(restored);
        assertThat(roomJson.get("numberOfTable").intValue()).isEqualTo(5);
        assertThat(roomJson.get("isActive").booleanValue()).isTrue();
        assertThat(roomJson.get("branchId").textValue()).isEqualTo(room.getBranchId());
    }

    @Test
    void readsLegacyRoomTypeMarkerAndDefaultsWithoutRewritingBson() {
        var roomId = new ObjectId();
        var restaurantId = new ObjectId();
        var branchId = new ObjectId();
        var rooms = mongo.getCollection("rooms");
        var raw = new Document("_id", roomId).append("restaurantId", restaurantId).append("branchId", branchId)
                .append("name", "Legacy room").append("_class", "com.dineaura.table.Room");
        rooms.insertOne(raw);

        Room restored = mongo.findById(roomId.toHexString(), Room.class);
        assertThat(restored).isNotNull();
        assertThat(restored.getRestaurantId()).isEqualTo(restaurantId.toHexString());
        assertThat(restored.getBranchId()).isEqualTo(branchId.toHexString());
        assertThat(restored.getNumberOfTable()).isZero();
        assertThat(restored.getIsActive()).isTrue();
        assertThat(restored.getIsSeed()).isNull();
        JsonNode roomJson = json.valueToTree(restored);
        assertThat(roomJson.path("id").asText()).isEqualTo(roomId.toHexString());
        assertThat(roomJson.path("_id").asText()).isEqualTo(roomId.toHexString());
        assertThat(roomJson.has("_class")).isFalse();
        assertThat(rooms.find(eq("_id", roomId)).first()).isEqualTo(raw);
    }

    @Test
    void tableRoundTripsCapacityAndIndependentAvailability() {
        var table = table(id(), id(), id());
        Document raw = insertAndRead(table, "tables");
        assertThat(raw.keySet()).containsExactlyInAnyOrder("_id", "restaurantId", "branchId", "roomId", "name",
                "capacity", "isAvailable", "isActive", "isSeed", "createdAt", "updatedAt");
        assertThat(raw.getInteger("capacity")).isEqualTo(4);
        assertThat(raw.getBoolean("isAvailable")).isFalse();
        assertThat(raw.getBoolean("isActive")).isTrue();
        Table restored = mongo.findById(table.getId(), Table.class);
        assertThat(restored).usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt").isEqualTo(table);
        JsonNode tableJson = json.valueToTree(restored);
        assertThat(tableJson.get("capacity").intValue()).isEqualTo(4);
        assertThat(tableJson.get("isAvailable").booleanValue()).isFalse();
        assertThat(tableJson.get("isActive").booleanValue()).isTrue();
        assertThat(tableJson.get("roomId").textValue()).isEqualTo(table.getRoomId());
    }

    @Test
    void referencesLinkTheFourCollectionsByBsonObjectId() {
        var restaurant = restaurant();
        restaurant.setSubscriptionId(id());
        Document restaurantRaw = insertAndRead(restaurant, "restaurants");
        assertThat(restaurantRaw.getObjectId("ownerId").toHexString()).isEqualTo(restaurant.getOwnerId());
        assertThat(restaurantRaw.getObjectId("subscriptionId").toHexString()).isEqualTo(restaurant.getSubscriptionId());
        var branch = branch(restaurant.getId());
        Document branchRaw = insertAndRead(branch, "branches");
        var room = room(restaurant.getId(), branch.getId());
        Document roomRaw = insertAndRead(room, "rooms");
        var table = table(restaurant.getId(), branch.getId(), room.getId());
        Document tableRaw = insertAndRead(table, "tables");

        assertThat(branchRaw.getObjectId("restaurantId")).isEqualTo(restaurantRaw.getObjectId("_id"));
        assertThat(roomRaw.getObjectId("restaurantId")).isEqualTo(restaurantRaw.getObjectId("_id"));
        assertThat(roomRaw.getObjectId("branchId")).isEqualTo(branchRaw.getObjectId("_id"));
        assertThat(tableRaw.getObjectId("restaurantId")).isEqualTo(restaurantRaw.getObjectId("_id"));
        assertThat(tableRaw.getObjectId("branchId")).isEqualTo(branchRaw.getObjectId("_id"));
        assertThat(tableRaw.getObjectId("roomId")).isEqualTo(roomRaw.getObjectId("_id"));
        assertThat(mongo.findById(table.getId(), Table.class).getRoomId()).isEqualTo(room.getId());
    }

    @Test
    void malformedReferencesCannotBeWrittenAsBsonStrings() {
        var restaurant = restaurant();
        restaurant.setOwnerId("invalid-id");
        assertThatThrownBy(() -> mongo.getConverter().write(restaurant, new Document()))
                .isInstanceOf(RuntimeException.class);
        var branch = branch(id());
        branch.setManagerIds(List.of(id(), "invalid-id"));
        assertThatThrownBy(() -> mongo.getConverter().write(branch, new Document()))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void embeddedDocumentsUseTheParentCollectionAndSensitiveFieldsStayOutOfJson() {
        var restaurant = restaurant();
        var subscription = new WaitForSubscription();
        subscription.setId(id());
        subscription.setNumberOfMonths(2);
        restaurant.setWaitForSubscription(subscription);
        restaurant.setDefaultBankAccount(bankAccount(new DefaultBankAccount()));
        Document restaurantRaw = insertAndRead(restaurant, "restaurants");
        Document waiting = restaurantRaw.get("waitForSubscription", Document.class);
        assertThat(waiting).isEqualTo(new Document("id", new ObjectId(subscription.getId())).append("numberOfMonths", 2));
        assertThat(restaurantRaw.get("settings", Document.class).keySet())
                .containsExactlyInAnyOrder("currency", "timezone", "taxRate");
        assertBankAccount(restaurantRaw.get("defaultBankAccount", Document.class));

        var branch = branch(restaurant.getId());
        branch.setCustomBankAccount(bankAccount(new BankAccount()));
        branch.setOpenningHours(List.of(openingHour()));
        insertAndRead(branch, "branches");
        assertThat(mongo.getCollectionNames()).isSubsetOf("restaurants", "branches", "rooms", "tables");

        JsonNode restaurantJson = json.valueToTree(mongo.findById(restaurant.getId(), Restaurant.class));
        assertThat(restaurantJson.path("_id").asText()).isEqualTo(restaurant.getId());
        assertThat(restaurantJson.path("id").asText()).isEqualTo(restaurant.getId());
        assertThat(restaurantJson.path("ownerId").asText()).isEqualTo(restaurant.getOwnerId());
        assertThat(restaurantJson.at("/waitForSubscription/id").asText()).isEqualTo(subscription.getId());
        assertPublicBankAccount(restaurantJson.path("defaultBankAccount"));
        JsonNode branchJson = json.valueToTree(mongo.findById(branch.getId(), Branch.class));
        assertPublicBankAccount(branchJson.path("customBankAccount"));
        assertThat(branchJson.at("/openningHours/0/dayOfWeek").asText()).isEqualTo("Monday");
        assertThat(branchJson.at("/openningHours/0/_id").isMissingNode()).isTrue();
        assertThat(branchJson.path("isActive").asBoolean()).isTrue();
    }

    @Test
    void insertAndSaveAuditAllFourModels() {
        assertAudit(restaurant(), "restaurants");
        assertAudit(branch(id()), "branches");
        assertAudit(room(id(), id()), "rooms");
        assertAudit(table(id(), id(), id()), "tables");
    }

    @Test
    void modelDefaultsPersistAndReadBack() {
        var restaurant = new Restaurant();
        Document restaurantRaw = insertAndRead(restaurant, "restaurants");
        assertThat(restaurantRaw.getString("logoLink")).isEqualTo(
                "https://static.vecteezy.com/system/resources/thumbnails/009/292/244/small/default-avatar-icon-of-social-media-user-vector.jpg");
        assertThat(restaurantRaw.getString("status")).isEqualTo("active");
        assertThat(restaurantRaw.getBoolean("usedTrial")).isFalse();
        assertThat(restaurantRaw.getInteger("numberOfBranches")).isZero();
        assertThat(restaurantRaw.get("settings", Document.class))
                .isEqualTo(new Document("currency", "VND").append("timezone", "Asia/Ho_Chi_Minh").append("taxRate", 10));
        assertThat(mongo.findById(restaurant.getId(), Restaurant.class)).usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt").isEqualTo(restaurant);

        var branch = new Branch();
        Document branchRaw = insertAndRead(branch, "branches");
        assertThat(branchRaw.getList("managerIds", ObjectId.class)).isEmpty();
        assertThat(branchRaw.getList("openningHours", Document.class)).isEmpty();
        assertThat(branchRaw.getBoolean("isActive")).isTrue();
        assertThat(branchRaw.getBoolean("isDeleted")).isFalse();
        assertThat(branchRaw).doesNotContainKey("isSeed");
        assertThat(mongo.findById(branch.getId(), Branch.class)).usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt").isEqualTo(branch);

        var room = new Room();
        Document roomRaw = insertAndRead(room, "rooms");
        assertThat(roomRaw.getInteger("numberOfTable")).isZero();
        assertThat(roomRaw.getBoolean("isActive")).isTrue();
        assertThat(roomRaw).doesNotContainKey("isSeed");
        assertThat(mongo.findById(room.getId(), Room.class)).usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt").isEqualTo(room);

        var table = new Table();
        Document tableRaw = insertAndRead(table, "tables");
        assertThat(tableRaw.getBoolean("isAvailable")).isTrue();
        assertThat(tableRaw.getBoolean("isActive")).isTrue();
        assertThat(tableRaw).doesNotContainKeys("capacity", "isSeed");
        assertThat(mongo.findById(table.getId(), Table.class)).usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt").isEqualTo(table);
    }

    @Test
    void readsLegacyBsonWithMongooseMetadataAndNumericCounts() {
        var restaurantId = new ObjectId();
        var branchId = new ObjectId();
        var roomId = new ObjectId();
        var tableId = new ObjectId();
        var managerId = new ObjectId();
        var subscriptionId = new ObjectId();
        mongo.getCollection("restaurants").insertOne(legacy(restaurantId).append("ownerId", managerId)
                .append("numberOfBranches", 2L).append("waitForSubscription",
                        new Document("id", subscriptionId).append("numberOfMonths", 3.0)));
        mongo.getCollection("branches").insertOne(legacy(branchId).append("restaurantId", restaurantId.toHexString())
                .append("managerIds", List.of(managerId, id())).append("openningHours", List.of(
                        new Document("_id", new ObjectId()).append("dayOfWeek", "Sunday")
                                .append("openTime", "10:00").append("closeTime", "20:00"))));
        mongo.getCollection("rooms").insertOne(legacy(roomId).append("restaurantId", restaurantId)
                .append("branchId", branchId).append("numberOfTable", 5L));
        mongo.getCollection("tables").insertOne(legacy(tableId).append("restaurantId", restaurantId)
                .append("branchId", branchId).append("roomId", roomId).append("capacity", 4.0));

        var restaurant = mongo.findById(restaurantId.toHexString(), Restaurant.class);
        assertThat(restaurant.getOwnerId()).isEqualTo(managerId.toHexString());
        assertThat(restaurant.getNumberOfBranches()).isEqualTo(2);
        assertThat(restaurant.getWaitForSubscription().getId()).isEqualTo(subscriptionId.toHexString());
        assertThat(restaurant.getWaitForSubscription().getNumberOfMonths()).isEqualTo(3);
        var branch = mongo.findById(branchId.toHexString(), Branch.class);
        assertThat(branch.getRestaurantId()).isEqualTo(restaurantId.toHexString());
        assertThat(branch.getManagerIds()).hasSize(2).startsWith(managerId.toHexString());
        assertThat(branch.getOpenningHours()).extracting(OpeningHour::getDayOfWeek).containsExactly(DayOfWeek.Sunday);
        assertThat(mongo.findById(roomId.toHexString(), Room.class).getNumberOfTable()).isEqualTo(5);
        assertThat(mongo.findById(tableId.toHexString(), Table.class).getCapacity()).isEqualTo(4);
        assertThat(mongo.getCollection("branches").find(eq("_id", branchId)).first()).containsEntry("__v", 7);
    }

    private static Document insertAndRead(BaseDocument model, String collection) {
        assertThat(mongo.getCollectionName(model.getClass())).isEqualTo(collection);
        mongo.insert(model);
        return mongo.getCollection(collection).find(eq("_id", new ObjectId(model.getId()))).first();
    }

    private static void assertAudit(BaseDocument model, String collection) {
        Document inserted = insertAndRead(model, collection);
        Date createdAt = inserted.getDate("createdAt");
        assertThat(createdAt).isNotNull().isEqualTo(inserted.getDate("updatedAt"));
        var filter = eq("_id", inserted.getObjectId("_id"));
        Date previousUpdate = Date.from(createdAt.toInstant().minusSeconds(1));
        mongo.getCollection(collection).updateOne(filter, set("updatedAt", previousUpdate));
        var restored = mongo.findById(model.getId(), model.getClass());
        assertThat(restored.getCreatedAt()).isEqualTo(createdAt.toInstant());
        assertThat(restored.getUpdatedAt()).isEqualTo(previousUpdate.toInstant());
        mongo.save(restored);
        Document updated = mongo.getCollection(collection).find(filter).first();
        assertThat(updated.getDate("createdAt")).isEqualTo(createdAt);
        assertThat(updated.getDate("updatedAt")).isAfter(previousUpdate);
    }

    private static Document legacy(ObjectId id) {
        return new Document("_id", id).append("__v", 7);
    }

    private static String id() {
        return new ObjectId().toHexString();
    }

    private static Restaurant restaurant() {
        var restaurant = new Restaurant();
        restaurant.setName("DineAura Restaurant");
        restaurant.setSlug("dineaura");
        restaurant.setOwnerId(id());
        return restaurant;
    }

    private static Branch branch(String restaurantId) {
        var branch = new Branch();
        branch.setRestaurantId(restaurantId);
        branch.setManagerIds(List.of(id(), id()));
        branch.setName("Central Branch");
        branch.setAddress("Main Street");
        branch.setPhone("0123456789");
        branch.setIsSeed(false);
        return branch;
    }

    private static Room room(String restaurantId, String branchId) {
        var room = new Room();
        room.setRestaurantId(restaurantId);
        room.setBranchId(branchId);
        room.setName("Dining Room");
        room.setNumberOfTable(5);
        room.setIsSeed(false);
        return room;
    }

    private static Table table(String restaurantId, String branchId, String roomId) {
        var table = new Table();
        table.setRestaurantId(restaurantId);
        table.setBranchId(branchId);
        table.setRoomId(roomId);
        table.setName("Table 4");
        table.setCapacity(4);
        table.setIsAvailable(false);
        table.setIsSeed(false);
        return table;
    }

    private static OpeningHour openingHour() {
        var hour = new OpeningHour();
        hour.setDayOfWeek(DayOfWeek.Monday);
        hour.setOpenTime("08:00");
        hour.setCloseTime("22:00");
        return hour;
    }

    private static <T extends BankAccount> T bankAccount(T account) {
        account.setBankPin("970000");
        account.setBankName("Test Bank");
        account.setAccountName("Test Account");
        account.setAccountNumber("123456789");
        account.setCassoSecretToken(BANK_TOKEN);
        account.setIv("test-iv");
        account.setAuthTag("test-tag");
        return account;
    }

    private static void assertBankAccount(Document account) {
        assertThat(account).isEqualTo(new Document("bankPin", "970000").append("bankName", "Test Bank")
                .append("accountName", "Test Account").append("accountNumber", "123456789")
                .append("cassoSecretToken", BANK_TOKEN).append("iv", "test-iv").append("authTag", "test-tag"));
    }

    private static void assertPublicBankAccount(JsonNode account) {
        assertThat(account.path("bankName").asText()).isEqualTo("Test Bank");
        assertThat(account.has("accountNumber")).isFalse();
        assertThat(account.has("cassoSecretToken")).isFalse();
        assertThat(account.has("iv")).isFalse();
        assertThat(account.has("authTag")).isFalse();
    }
}
