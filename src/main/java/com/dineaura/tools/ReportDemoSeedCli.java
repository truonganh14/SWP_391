package com.dineaura.tools;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** One-shot, tenant-scoped reporting data seed. Run only against the shared dev database. */
@SpringBootConfiguration
@EnableAutoConfiguration
public class ReportDemoSeedCli {
    private static final String SEED_KEY = "dineaura-report-demo-v1";
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final double TAX_RATE = 8d;
    private static final List<List<LineSpec>> ORDERS = List.of(
            List.of(new LineSpec("Phở bò tái", 69_000, 2), new LineSpec("Trà đào cam sả", 39_000, 1)),
            List.of(new LineSpec("Bún chả Hà Nội", 78_000, 2), new LineSpec("Cà phê sữa đá", 29_000, 1)),
            List.of(new LineSpec("Cơm tấm sườn nướng", 105_000, 3), new LineSpec("Trà đào cam sả", 39_000, 2)),
            List.of(new LineSpec("Phở bò tái", 69_000, 1), new LineSpec("Bún chả Hà Nội", 78_000, 2)),
            List.of(new LineSpec("Phở bò tái", 69_000, 3), new LineSpec("Chè khúc bạch", 32_000, 1)),
            List.of(new LineSpec("Bún chả Hà Nội", 78_000, 2), new LineSpec("Cơm tấm sườn nướng", 105_000, 1)),
            List.of(new LineSpec("Cơm tấm sườn nướng", 105_000, 2), new LineSpec("Cà phê sữa đá", 29_000, 2)),
            List.of(new LineSpec("Phở bò tái", 69_000, 1), new LineSpec("Bún chả Hà Nội", 78_000, 2)),
            List.of(new LineSpec("Phở bò tái", 69_000, 3), new LineSpec("Chè khúc bạch", 32_000, 1)),
            List.of(new LineSpec("Bún chả Hà Nội", 78_000, 2), new LineSpec("Cơm tấm sườn nướng", 105_000, 1)),
            List.of(new LineSpec("Cơm tấm sườn nướng", 105_000, 2), new LineSpec("Cà phê sữa đá", 29_000, 2)),
            List.of(new LineSpec("Phở bò tái", 69_000, 2), new LineSpec("Trà đào cam sả", 39_000, 1)),
            List.of(new LineSpec("Bún chả Hà Nội", 78_000, 2), new LineSpec("Cà phê sữa đá", 29_000, 1)),
            List.of(new LineSpec("Cơm tấm sườn nướng", 105_000, 3), new LineSpec("Trà đào cam sả", 39_000, 1))
    );

    private record LineSpec(String name, long price, int quantity) {}

    public static void main(String[] args) {
        String branchId = option(args, "branch-id");
        if (!ObjectId.isValid(branchId)) {
            throw new IllegalArgumentException("Pass a valid --branch-id ObjectId.");
        }
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(ReportDemoSeedCli.class)
                .web(WebApplicationType.NONE)
                .properties("app.admin.email=", "app.admin.password=")
                .run(args)) {
            seed(context.getBean(MongoTemplate.class), new ObjectId(branchId));
        }
    }

    private static void seed(MongoTemplate mongo, ObjectId branchId) {
        String database = mongo.getDb().getName();
        if (!"dineaura_dev".equals(database)) {
            throw new IllegalStateException("Refusing to seed database other than dineaura_dev.");
        }
        Document branch = mongo.getCollection("branches").find(new Document("_id", branchId)).first();
        if (branch == null || Boolean.TRUE.equals(branch.getBoolean("isDeleted"))) {
            throw new IllegalArgumentException("Branch id was not found in dineaura_dev or is deleted.");
        }
        ObjectId restaurantId = branch.getObjectId("restaurantId");
        if (restaurantId == null || mongo.getCollection("restaurants")
                .find(new Document("_id", restaurantId)).first() == null) {
            throw new IllegalArgumentException("The selected branch has no valid restaurant.");
        }

        Query ownedSeed = Query.query(new Criteria().andOperator(
                Criteria.where("analyticsDemoSeed").is(SEED_KEY),
                Criteria.where("restaurantId").is(restaurantId),
                Criteria.where("branchId").is(branchId)));
        for (String collection : List.of("payments", "orders", "orderitems")) {
            mongo.remove(ownedSeed, collection);
        }

        LocalDate today = LocalDate.now(ZONE);
        int orderNumber = 0;
        for (int dayOffset = ORDERS.size() - 1; dayOffset >= 0; dayOffset--) {
            LocalDate date = today.minusDays(dayOffset);
            LocalTime time = LocalTime.of(10 + (orderNumber * 3 % 11), (orderNumber * 13) % 60);
            Instant paidAt = date.atTime(time).atZone(ZONE).toInstant();
            List<LineSpec> specs = ORDERS.get(orderNumber);
            ObjectId orderId = new ObjectId();
            List<Document> lines = new ArrayList<>();
            List<ObjectId> itemIds = new ArrayList<>();
            long subtotal = 0;
            long tax = 0;

            for (LineSpec spec : specs) {
                ObjectId itemId = new ObjectId();
                itemIds.add(itemId);
                long lineSubtotal = spec.price() * spec.quantity();
                long lineTax = Math.round(lineSubtotal * TAX_RATE / 100d);
                subtotal += lineSubtotal;
                tax += lineTax;
                lines.add(new Document("orderItemId", itemId).append("menuItemId", null)
                        .append("name", spec.name()).append("quantity", spec.quantity())
                        .append("subtotal", lineSubtotal).append("tax", lineTax)
                        .append("total", lineSubtotal + lineTax));
            }
            long total = subtotal + tax;
            Date createdAt = Date.from(paidAt);

            mongo.getCollection("orders").insertOne(new Document("_id", orderId)
                    .append("restaurantId", restaurantId).append("branchId", branchId)
                    .append("isPaid", true).append("subtotal", subtotal).append("taxAmount", tax)
                    .append("total", total).append("isSeed", true).append("analyticsDemoSeed", SEED_KEY)
                    .append("createdAt", createdAt).append("updatedAt", createdAt));

            for (int lineIndex = 0; lineIndex < specs.size(); lineIndex++) {
                LineSpec spec = specs.get(lineIndex);
                ObjectId itemId = itemIds.get(lineIndex);
                mongo.getCollection("orderitems").insertOne(new Document("_id", itemId)
                        .append("restaurantId", restaurantId).append("branchId", branchId)
                        .append("orderId", orderId).append("menuItemId", null)
                        .append("nameSnapshot", spec.name()).append("priceSnapshot", (double) spec.price())
                        .append("taxRateSnapshot", TAX_RATE).append("quantity", spec.quantity())
                        .append("status", "served").append("isSeed", true).append("analyticsDemoSeed", SEED_KEY)
                        .append("createdAt", createdAt).append("updatedAt", createdAt));
            }

            String method = orderNumber % 2 == 0 ? "cash" : "online";
            mongo.getCollection("payments").insertOne(new Document("_id", new ObjectId())
                    .append("paymentType", "order").append("restaurantId", restaurantId)
                    .append("branchId", branchId).append("method", method).append("paymentSuccess", true)
                    .append("amount", (double) total).append("paidAt", createdAt)
                    .append("invoice", new Document("orderIds", List.of(orderId)).append("lines", lines)
                            .append("subtotal", subtotal).append("tax", tax).append("total", total)
                            .append("tableName", "Bàn demo").append("payable", true))
                    .append("analyticsDemoSeed", SEED_KEY).append("createdAt", createdAt).append("updatedAt", createdAt));
            orderNumber++;
        }
        System.out.printf("Seeded 14 paid demo orders, 14 payments, and 28 order items for branch %s in %s.%n",
                branchId, database);
    }

    private static String option(String[] args, String key) {
        String prefix = "--" + key + "=";
        for (String arg : args) if (arg.startsWith(prefix)) return arg.substring(prefix.length());
        return "";
    }
}
