package com.dineaura.tools;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** One-shot, branch-scoped activity history demo seed. */
@SpringBootConfiguration
@EnableAutoConfiguration
public class ActivityDemoSeedCli {
    private static final String SEED_KEY = "dineaura-activity-demo-v1";
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private record Actor(ObjectId id, String name, String email, String role) {}
    private record Event(String category, String role, String action, String description,
                         String targetType, String targetLabel, String field, Object before, Object after) {}

    private static final List<Event> EVENTS = List.of(
            new Event("branch", "OWNER", "BRANCH_UPDATED", "Cập nhật số điện thoại liên hệ chi nhánh.", "branch", "Chi nhánh", "phone", "0908123456", "0908345678"),
            new Event("room", "MANAGER", "ROOM_CREATED", "Tạo khu vực phục vụ mới.", "room", "Sân vườn", "isActive", null, true),
            new Event("table", "MANAGER", "TABLE_AVAILABILITY_CHANGED", "Giữ bàn để chuẩn bị đón khách.", "table", "Bàn V12", "isAvailable", true, false),
            new Event("menu", "OWNER", "MENU_ITEM_UPDATED", "Cập nhật mô tả món trong thực đơn gốc.", "menu_item", "Bún bò Huế", "description", "Bún bò", "Bún bò Huế nấu cùng sa tế nhà làm"),
            new Event("branch_menu", "MANAGER", "BRANCH_MENU_PRICE_UPDATED", "Điều chỉnh giá bán riêng tại chi nhánh.", "branch_menu", "Trà đào cam sả", "price", 35000, 39000),
            new Event("order", "STAFF", "ORDER_ITEM_CONFIRMED", "Xác nhận món trong đơn để chuyển đến bếp.", "order", "Đơn tại bàn V12", "status", "pending", "confirmed"),
            new Event("payment", "STAFF", "PAYMENT_CONFIRMED", "Xác nhận giao dịch chuyển khoản cho hóa đơn.", "payment", "Hóa đơn bàn V12", "paymentStatus", "pending", "paid"),
            new Event("settings", "OWNER", "BRANCH_HOURS_UPDATED", "Cập nhật giờ mở cửa ngày cuối tuần.", "branch", "Chi nhánh", "openTime", "08:00", "08:30"),
            new Event("auth", "MANAGER", "LOGIN_SUCCEEDED", "Đăng nhập thành công vào trang quản lý.", "account", "Tài khoản quản lý", "lastLoginAt", null, "Hôm nay"),
            new Event("account", "OWNER", "STAFF_ASSIGNED", "Gán nhân viên vào chi nhánh.", "account", "Nhân viên phục vụ", "branchAssignment", "Chưa gán", "Chi nhánh hiện tại"),
            new Event("table", "MANAGER", "TABLE_RELEASED", "Giải phóng bàn sau khi khách rời đi.", "table", "Bàn V12", "isAvailable", false, true),
            new Event("room", "OWNER", "ROOM_STATUS_CHANGED", "Ẩn khu vực trong thời gian bảo trì.", "room", "Phòng riêng", "isActive", true, false),
            new Event("menu", "OWNER", "MENU_CATEGORY_CREATED", "Tạo danh mục món mới.", "menu_category", "Món theo mùa", "name", null, "Món theo mùa"),
            new Event("branch_menu", "MANAGER", "BRANCH_MENU_ITEM_VISIBILITY_CHANGED", "Ẩn món khỏi thực đơn chi nhánh.", "branch_menu", "Chè khúc bạch", "isHidden", false, true),
            new Event("order", "STAFF", "ORDER_ITEM_SERVED", "Đánh dấu món đã phục vụ khách.", "order", "Đơn tại bàn V08", "status", "ready", "served"),
            new Event("payment", "OWNER", "CASH_PAYMENT_RECEIVED", "Ghi nhận thanh toán tiền mặt cho hóa đơn.", "payment", "Hóa đơn bàn V08", "paymentMethod", "Chưa thanh toán", "Tiền mặt"),
            new Event("settings", "OWNER", "BRANCH_ADDRESS_UPDATED", "Cập nhật địa chỉ chi tiết của chi nhánh.", "branch", "Chi nhánh", "addressDetail", "12 Nguyễn Huệ", "18 Nguyễn Huệ"),
            new Event("auth", "STAFF", "LOGIN_SUCCEEDED", "Nhân viên đăng nhập vào hệ thống.", "account", "Nhân viên phục vụ", "lastLoginAt", null, "Hôm nay"),
            new Event("account", "MANAGER", "STAFF_STATUS_UPDATED", "Mở khóa tài khoản nhân viên.", "account", "Nhân viên phục vụ", "status", "inactive", "active"),
            new Event("subscription", "OWNER", "SUBSCRIPTION_RENEWED", "Gia hạn gói dịch vụ quản lý nhà hàng.", "subscription", "Gói hiện tại", "status", "sắp hết hạn", "đang hoạt động"),
            new Event("branch", "OWNER", "BRANCH_STATUS_ENABLED", "Kích hoạt lại hoạt động của chi nhánh.", "branch", "Chi nhánh", "isActive", false, true),
            new Event("table", "STAFF", "TABLE_PRIORITY_UPDATED", "Cập nhật thứ tự hiển thị bàn trong khu vực.", "table", "Bàn V08", "priority", 3, 1),
            new Event("branch_menu", "OWNER", "BRANCH_MENU_SOLD_OUT", "Báo món tạm hết trong ngày.", "branch_menu", "Bánh flan", "isSoldOutToday", false, true),
            new Event("order", "MANAGER", "ORDER_CANCELLED", "Hủy món theo yêu cầu của khách.", "order", "Đơn tại bàn V05", "status", "confirmed", "cancelled")
    );

    public static void main(String[] args) {
        String branchValue = option(args, "branch-id");
        if (!ObjectId.isValid(branchValue)) throw new IllegalArgumentException("Pass a valid --branch-id ObjectId.");
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(ActivityDemoSeedCli.class)
                .web(WebApplicationType.NONE)
                .properties("app.admin.email=", "app.admin.password=")
                .run(args)) {
            seed(context.getBean(MongoTemplate.class), new ObjectId(branchValue));
        }
    }

    private static void seed(MongoTemplate mongo, ObjectId branchId) {
        if (!"dineaura_dev".equals(mongo.getDb().getName())) {
            throw new IllegalStateException("Refusing to seed database other than dineaura_dev.");
        }
        Document branch = mongo.getCollection("branches").find(new Document("_id", branchId)).first();
        if (branch == null || Boolean.TRUE.equals(branch.getBoolean("isDeleted"))) {
            throw new IllegalArgumentException("Branch id was not found in dineaura_dev or is deleted.");
        }
        ObjectId restaurantId = branch.getObjectId("restaurantId");
        Document restaurant = restaurantId == null ? null
                : mongo.getCollection("restaurants").find(new Document("_id", restaurantId)).first();
        if (restaurant == null) throw new IllegalArgumentException("The selected branch has no valid restaurant.");

        List<Actor> actors = actors(mongo, branch, restaurant, restaurantId);
        if (actors.isEmpty()) throw new IllegalArgumentException("No real branch users are available for demo records.");

        Query oldDemo = Query.query(new Criteria().andOperator(
                Criteria.where("demoSeed").is(SEED_KEY),
                Criteria.where("restaurantId").is(restaurantId),
                Criteria.where("branchId").is(branchId)));
        mongo.remove(oldDemo, "audit_logs");

        LocalDate today = LocalDate.now(ZONE);
        List<Document> documents = new ArrayList<>();
        for (int i = 0; i < EVENTS.size(); i++) {
            Event event = EVENTS.get(i);
            Actor actor = chooseActor(actors, event.role(), i);
            LocalDate date = today.minusDays((i * 7L / EVENTS.size()) + (i % 4));
            var time = LocalTime.of(9 + (i * 3 % 11), (i * 17) % 60);
            Date createdAt = Date.from(date.atTime(time).atZone(ZONE).toInstant());
            ObjectId logId = new ObjectId();
            List<Document> changes = event.field() == null ? List.of() : List.of(new Document("field", event.field())
                    .append("before", event.before()).append("after", event.after()));
            documents.add(new Document("_id", logId).append("restaurantId", restaurantId).append("branchId", branchId)
                    .append("actorId", actor.id()).append("actorName", actor.name()).append("actorEmail", actor.email())
                    .append("actorRole", actor.role()).append("category", event.category()).append("action", event.action())
                    .append("description", event.description()).append("ipAddress", demoIp(i))
                    .append("targetType", event.targetType()).append("targetId", new ObjectId())
                    .append("targetLabel", event.targetLabel()).append("changes", changes)
                    .append("before", event.field() == null ? null : new Document(event.field(), event.before()))
                    .append("after", event.field() == null ? null : new Document(event.field(), event.after()))
                    .append("isDemo", true).append("demoSeed", SEED_KEY)
                    .append("createdAt", createdAt).append("updatedAt", createdAt));
        }
        mongo.getCollection("audit_logs").insertMany(documents);
        System.out.printf("Seeded %d marked activity demo records for branch %s in %s.%n", documents.size(), branchId,
                mongo.getDb().getName());
    }

    private static List<Actor> actors(MongoTemplate mongo, Document branch, Document restaurant, ObjectId restaurantId) {
        List<ObjectId> actorIds = new ArrayList<>();
        Object ownerId = restaurant.get("ownerId");
        if (ownerId instanceof ObjectId id) actorIds.add(id);
        Object managerIds = branch.get("managerIds");
        if (managerIds instanceof List<?> managers) managers.stream().filter(ObjectId.class::isInstance)
                .map(ObjectId.class::cast).forEach(actorIds::add);
        if (actorIds.isEmpty()) return List.of();
        List<Actor> result = new ArrayList<>();
        for (Document user : mongo.getCollection("users").find(new Document("_id", new Document("$in", actorIds)))) {
            Object id = user.getObjectId("_id");
            String role = user.getString("role");
            if (id instanceof ObjectId objectId && role != null && List.of("OWNER", "MANAGER", "STAFF").contains(role)) {
                result.add(new Actor(objectId, value(user.getString("name"), role.equals("OWNER") ? "Chủ nhà hàng" : "Quản lý chi nhánh"),
                        value(user.getString("email"), null), role));
            }
        }
        if (result.stream().noneMatch(actor -> "OWNER".equals(actor.role()))) {
            Document owner = mongo.getCollection("users").find(new Document("_id", restaurant.get("ownerId"))).first();
            if (owner != null && owner.get("_id") instanceof ObjectId id) {
                result.add(new Actor(id, value(owner.getString("name"), "Chủ nhà hàng"), owner.getString("email"), "OWNER"));
            }
        }
        return result;
    }

    private static Actor chooseActor(List<Actor> actors, String role, int index) {
        return actors.stream().filter(actor -> actor.role().equals(role)).findFirst()
                .orElseGet(() -> actors.get(index % actors.size()));
    }

    private static String demoIp(int index) {
        return "192.0.2." + (20 + index); // TEST-NET-1 documentation range
    }

    private static String value(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String option(String[] args, String key) {
        String prefix = "--" + key + "=";
        for (String arg : args) if (arg.startsWith(prefix)) return arg.substring(prefix.length());
        return "";
    }
}
