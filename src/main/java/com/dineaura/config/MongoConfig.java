package com.dineaura.config;

import com.mongodb.event.ClusterDescriptionChangedEvent;
import com.mongodb.event.ClusterListener;
import com.mongodb.event.ClusterOpeningEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.mongo.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import static java.util.concurrent.TimeUnit.SECONDS;

@Slf4j
@Configuration(proxyBeanMethods = false)
class MongoConfig {
    @Bean
    @Order(-1) // Set defaults before Spring Boot applies explicit URI options.
    MongoClientSettingsBuilderCustomizer mongoConnectionDefaults() {
        return builder -> builder
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(3, SECONDS)
                        .addClusterListener(new ConnectionStatusLogger()))
                .applyToSocketSettings(socket -> socket.connectTimeout(2, SECONDS).readTimeout(3, SECONDS))
                .applyToConnectionPoolSettings(pool -> pool.maxWaitTime(3, SECONDS))
                .applyToServerSettings(server -> server.heartbeatFrequency(2, SECONDS))
                .retryReads(true)
                .retryWrites(true);
    }

    private static class ConnectionStatusLogger implements ClusterListener {
        private Boolean reachable;

        @Override
        public void clusterOpening(ClusterOpeningEvent event) {
            log.info("Waiting for MongoDB server discovery");
        }

        @Override
        public synchronized void clusterDescriptionChanged(ClusterDescriptionChangedEvent event) {
            var cluster = event.getNewDescription();
            boolean available = cluster.hasWritableServer();
            if (reachable == null && !available && cluster.getSrvResolutionException() == null
                    && cluster.getServerDescriptions().stream().allMatch(server -> server.getException() == null)) {
                return;
            }
            if (reachable == null || available != reachable) {
                if (available) {
                    log.info(Boolean.FALSE.equals(reachable) ? "MongoDB connectivity restored" : "MongoDB server available");
                } else {
                    log.warn("MongoDB server unavailable");
                }
                reachable = available;
            }
        }
    }
}
