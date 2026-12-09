package com.dineaura.config;

import com.dineaura.branch.Branch;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.room.Room;
import com.dineaura.table.Table;
import com.mongodb.event.ClusterDescriptionChangedEvent;
import com.mongodb.event.ClusterListener;
import com.mongodb.event.ClusterOpeningEvent;
import lombok.extern.slf4j.Slf4j;
import org.bson.conversions.Bson;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.mongo.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.convert.DefaultMongoTypeMapper;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.util.TypeInformation;

import java.util.Set;

import static java.util.concurrent.TimeUnit.SECONDS;

@Slf4j
@Configuration(proxyBeanMethods = false)
class MongoConfig {
    private static final Set<Class<?>> LEGACY_DOCUMENTS = Set.of(
            Restaurant.class, Branch.class, Room.class, Table.class);

    @Bean
    static BeanPostProcessor legacyDocumentTypeMapping() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof MappingMongoConverter converter) {
                    converter.setTypeMapper(new DefaultMongoTypeMapper(DefaultMongoTypeMapper.DEFAULT_TYPE_KEY,
                            converter.getMappingContext(), converter::getWriteTarget) {
                        @Override
                        public void writeType(TypeInformation<?> type, Bson target) {
                            // Legacy collections use concrete document types and have no _class field.
                            if (!LEGACY_DOCUMENTS.contains(type.getType())) {
                                super.writeType(type, target);
                            }
                        }
                    });
                }
                return bean;
            }
        };
    }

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
