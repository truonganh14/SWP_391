package com.dineaura.menu;

import com.dineaura.menu.repository.MenuQuotaRepositoryImpl;
import com.dineaura.menu.repository.MenuQuotaRepository.SoldCounts;
import com.dineaura.order.Order;
import com.dineaura.order.OrderItem;
import com.dineaura.order.OrderItemStatus;
import com.mongodb.client.MongoClients;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "DINEAURA_TEST_MONGOD", matches = ".+")
class MenuQuotaRepositoryIntegrationTest {
    @Test
    void countsOnlyActiveServingsForThisBranchAndBusinessDay(@TempDir Path data) throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        Process server = new ProcessBuilder(System.getenv("DINEAURA_TEST_MONGOD"), "--dbpath", data.toString(),
                "--bind_ip", "127.0.0.1", "--port", Integer.toString(port))
                .redirectErrorStream(true).redirectOutput(data.resolve("mongo.log").toFile()).start();
        try (var client = MongoClients.create("mongodb://127.0.0.1:" + port)) {
            var mongo = new MongoTemplate(client, "menu_quota_test");
            var repository = new MenuQuotaRepositoryImpl(mongo);
            String branch = new ObjectId().toHexString();
            String dish = new ObjectId().toHexString();
            Instant start = Instant.parse("2026-12-16T17:00:00Z");
            add(mongo, branch, dish, start.minusSeconds(1), 4);
            add(mongo, new ObjectId().toHexString(), dish, start, 7);
            OrderItem item = add(mongo, branch, dish, start, 2);
            Instant previous = start.minusSeconds(86400);
            Instant end = start.plusSeconds(86400);
            assertThat(repository.soldCountsForBranch(branch, start, previous, previous, end))
                    .containsEntry(dish, new SoldCounts(2, 6, 6));
            item.setStatus(OrderItemStatus.CANCELLED);
            mongo.save(item);
            assertThat(repository.soldCountsForBranch(branch, start, previous, previous, end))
                    .containsEntry(dish, new SoldCounts(0, 4, 4));
        } finally {
            server.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
            // Windows can hold the database files briefly after mongod exits.
            for (int attempt = 0; attempt < 50; attempt++) {
                try {
                    org.springframework.util.FileSystemUtils.deleteRecursively(data);
                    break;
                } catch (java.nio.file.FileSystemException locked) {
                    Thread.sleep(100);
                }
            }
        }
    }

    private OrderItem add(MongoTemplate mongo, String branch, String dish, Instant time, int quantity) {
        Order order = new Order();
        order.setBranchId(branch);
        order.setCreatedAt(time);
        mongo.insert(order);
        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setMenuItemId(dish);
        item.setQuantity(quantity);
        item.setStatus(OrderItemStatus.PENDING);
        return mongo.insert(item);
    }
}
