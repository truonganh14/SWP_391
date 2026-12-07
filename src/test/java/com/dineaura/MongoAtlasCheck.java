package com.dineaura;

import com.dineaura.branch.Branch;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

// Run explicitly with -Dtest=MongoAtlasCheck.
class MongoAtlasCheck {
    @Test
    void pingsAtlasAndReadsOneBranch() {
        String uri = System.getenv("MONGODB_URI");
        assertTrue(uri != null && uri.startsWith("mongodb+srv://"),
                "Set MONGODB_URI to the Atlas SRV connection string before running this check.");

        String step = "Spring Boot startup";
        try (var app = new SpringApplicationBuilder(DineauraApplication.class)
                .profiles("atlas")
                .run("--server.address=127.0.0.1", "--server.port=0", "--spring.main.banner-mode=off",
                        "--logging.level.root=OFF", "--spring.data.mongodb.auto-index-creation=false")) {
            var mongo = app.getBean(MongoTemplate.class);
            assertEquals("dineaura_dev", mongo.getDb().getName());

            step = "MongoDB ping";
            var reply = mongo.executeCommand(new Document("ping", 1));
            assertEquals(1.0, reply.get("ok", Number.class).doubleValue());
            System.out.println("Atlas ping: OK");

            step = "Read branches";
            var branch = mongo.findOne(new Query(), Branch.class);
            assertNotNull(branch, "The branches collection returned no document to check.");
            assertTrue(ObjectId.isValid(branch.getId()), "Expected a branch with an ObjectId.");
            System.out.println("Atlas branches read: OK");
        } catch (RuntimeException ex) {
            Throwable cause = ex;
            while (cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            fail(step + " failed (" + cause.getClass().getSimpleName() + ")");
        }
    }
}
