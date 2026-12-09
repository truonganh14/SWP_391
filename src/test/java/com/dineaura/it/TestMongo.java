package com.dineaura.it;

import de.bwaldvogel.mongo.MongoServer;
import de.bwaldvogel.mongo.backend.memory.MemoryBackend;

import java.net.InetSocketAddress;

/** MongoDB gia lap trong bo nho (mot server cho ca JVM test), moi lop test dung mot database rieng. */
final class TestMongo {
    private static final MongoServer SERVER = new MongoServer(new MemoryBackend());
    private static final InetSocketAddress ADDRESS = SERVER.bind();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(SERVER::shutdownNow));
    }

    private TestMongo() {
    }

    static String uri(String database) {
        return "mongodb://localhost:" + ADDRESS.getPort() + "/" + database;
    }
}
