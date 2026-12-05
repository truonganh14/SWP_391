package com.dineaura.branch;

import com.dineaura.common.ApiException;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class BranchSubscriptionTest {
    private final BranchSubscription subscriptions = new BranchSubscription(mock(MongoTemplate.class));

    @Test
    void aWholeNumberFromMongooseDefinesTheBoundary() {
        var plan = new Document("numberOfBranch", 2.0);
        assertThatCode(() -> subscriptions.requireAvailableSlot(plan, 1)).doesNotThrowAnyException();
        assertThatThrownBy(() -> subscriptions.requireAvailableSlot(plan, 2))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.getErrorCode()).isEqualTo("MAX_BRANCHES_REACHED"));
    }

    @Test
    void malformedPlanLimitsAreRejected() {
        for (Object invalid : new Object[] {null, "2", -1, 2.5, Double.NaN, Double.POSITIVE_INFINITY}) {
            var plan = new Document("numberOfBranch", invalid);
            assertThatThrownBy(() -> subscriptions.requireAvailableSlot(plan, 0))
                    .isInstanceOfSatisfying(ApiException.class, error ->
                            assertThat(error.getErrorCode()).isEqualTo("SUBSCRIPTION_INVALID"));
        }
    }
}
