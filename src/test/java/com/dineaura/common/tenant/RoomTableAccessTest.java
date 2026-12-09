package com.dineaura.common.tenant;

import com.dineaura.common.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoomTableAccessTest {
    private static final String FIRST = "6748762d9758a962e4dfbd83";
    private static final String SECOND = "6748762d9758a962e4dfbd84";

    @Test
    void canonicalizesAndDeduplicatesMoveIdsInRequestOrder() {
        assertThat(RoomTableAccess.canonicalIds(List.of(SECOND, FIRST.toUpperCase(), FIRST), "tableIds", false))
                .containsExactly(SECOND, FIRST);
    }

    @Test
    void rejectsRepeatedIdsAndInvalidObjectIds() {
        assertThatThrownBy(() -> RoomTableAccess.canonicalIds(List.of(FIRST, FIRST.toUpperCase()), "roomIds", true))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getErrorCode()).isEqualTo("DUPLICATE_IDS"));
        assertThatThrownBy(() -> RoomTableAccess.canonicalIds(List.of(FIRST, "invalid"), "tableIds", false))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getErrorCode()).isEqualTo("INVALID_ID"));
    }
}
