package com.dineaura.table;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class TableSessionsTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final TableSessions sessions = new TableSessions(mongo);

    @Test
    void reserveMarksLegacyQrSessionAsNotOrdered() {
        Table table = table();
        Document legacySession = new Document("_id", new ObjectId());
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("guestsessions"))).thenReturn(legacySession);

        sessions.reserve(table);

        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongo).updateFirst(any(Query.class), update.capture(), eq("guestsessions"));
        assertThat(update.getValue().getUpdateObject().get("$set", Document.class).getBoolean("hasOrder"))
                .isFalse();
    }

    @Test
    void reserveDoesNotClearAnExistingOrder() {
        Table table = table();
        Document orderedSession = new Document("_id", new ObjectId()).append("hasOrder", true);
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("guestsessions"))).thenReturn(orderedSession);

        sessions.reserve(table);

        verify(mongo).findOne(any(Query.class), eq(Document.class), eq("guestsessions"));
        verifyNoMoreInteractions(mongo);
    }

    private static Table table() {
        Table table = new Table();
        table.setId(new ObjectId().toHexString());
        table.setRestaurantId(new ObjectId().toHexString());
        table.setBranchId(new ObjectId().toHexString());
        return table;
    }
}
