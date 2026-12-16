package com.dineaura.branch;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.user.Role;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;
import org.springframework.http.HttpStatus;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BranchServiceTest {
    private static final String BRANCH_ID = "6748762d9758a962e4dfbd81";
    private static final String RESTAURANT_ID = "6748762d9758a962e4dfbd80";
    private static final String OWNER_ID = "6748762d9758a962e4dfbd82";
    private static final String OTHER_RESTAURANT_ID = "6748762d9758a962e4dfbd83";

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final TenantService tenants = mock(TenantService.class);
    private final BranchSubscription subscriptions = mock(BranchSubscription.class);
    private final BranchMutationLock mutations = mock(BranchMutationLock.class);
    private final BranchMutationLock.Lease lease = mock(BranchMutationLock.Lease.class);
    private final BranchService service = new BranchService(mongo, tenants, subscriptions, mutations);

    @BeforeEach
    void setUp() {
        when(tenants.currentContext()).thenReturn(new TenantContext(OWNER_ID, Role.OWNER,
                TenantContext.Scope.RESTAURANT, RESTAURANT_ID, Set.of()));
        when(tenants.requireRestaurant(RESTAURANT_ID)).thenReturn(new Restaurant());
        when(tenants.requireBranch(BRANCH_ID)).thenReturn(branch("Danang"));
        when(mutations.acquire(RESTAURANT_ID)).thenReturn(lease);
    }

    @Test
    void updatesAnUnusedNameWhileHoldingTheSameLockAsCreate() {
        returnUpdatedBranch("Hue");

        assertThat(updateName("Hue").name()).isEqualTo("Hue");

        var order = inOrder(mutations, tenants, mongo, lease);
        order.verify(tenants).requireBranch(BRANCH_ID);
        order.verify(mutations).acquire(RESTAURANT_ID);
        order.verify(tenants).requireBranch(BRANCH_ID);
        order.verify(mongo).exists(any(Query.class), eq(Branch.class));
        order.verify(mongo).findAndModify(any(Query.class), any(UpdateDefinition.class),
                any(FindAndModifyOptions.class), eq(Branch.class));
        order.verify(lease).close();
    }

    @Test
    void rejectsAnotherBranchInTheSameRestaurantAndReleasesTheLock() {
        when(mongo.exists(any(Query.class), eq(Branch.class))).thenReturn(true);

        assertNameConflict("Hanoi");

        assertThat(duplicateQuery()).containsEntry("restaurantId", RESTAURANT_ID)
                .containsEntry("name", "Hanoi").containsEntry("id", new Document("$ne", BRANCH_ID));
        verify(mongo, never()).findAndModify(any(Query.class), any(UpdateDefinition.class),
                any(FindAndModifyOptions.class), eq(Branch.class));
        verify(lease).close();
    }

    @Test
    void keepsTheCurrentNameWithoutCheckingForLegacyDuplicates() {
        returnUpdatedBranch("Danang");

        assertThat(updateName("Danang").name()).isEqualTo("Danang");

        verify(mutations).acquire(RESTAURANT_ID);
        verify(mongo, never()).exists(any(Query.class), eq(Branch.class));
        verify(lease).close();
    }

    @Test
    void stripsWhitespaceBeforeCheckingAndWritingTheName() {
        returnUpdatedBranch("Hue");

        updateName("  Hue  ");

        assertThat(duplicateQuery()).containsEntry("name", "Hue");
        assertThat(updateDocument()).contains("\"$literal\": \"Hue\"").doesNotContain("  Hue  ");
    }

    @Test
    void scopesTheNameCheckToTheCurrentRestaurant() {
        when(mongo.exists(any(Query.class), eq(Branch.class))).thenAnswer(invocation ->
                OTHER_RESTAURANT_ID.equals(invocation.<Query>getArgument(0).getQueryObject().getString("restaurantId")));
        returnUpdatedBranch("Other restaurant branch");

        assertThat(updateName("Other restaurant branch").name()).isEqualTo("Other restaurant branch");
        assertThat(duplicateQuery()).containsEntry("restaurantId", RESTAURANT_ID);
    }

    @Test
    void anUpdateWithoutANameLeavesTheNameUntouchedAndDoesNotAcquireTheLock() {
        returnUpdatedBranch("Danang");

        assertThat(service.update(BRANCH_ID, new BranchRequest(null, null, "0909999999", null, null)).name())
                .isEqualTo("Danang");

        assertThat(updateDocument()).contains("\"phone\"").doesNotContain("\"name\"");
        verifyNoInteractions(mutations);
        verify(mongo, never()).exists(any(Query.class), eq(Branch.class));
    }

    @Test
    void updatesAutoAssignNewMenuItemsWithoutRequiringOtherFields() {
        Branch saved = branch("Danang");
        saved.setAutoAssignNewMenuItems(true);
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(Branch.class))).thenReturn(saved);

        BranchResponse<String> response = service.update(BRANCH_ID,
                new BranchRequest(null, null, null, null, null, true));

        assertThat(response.autoAssignNewMenuItems()).isTrue();
        assertThat(updateDocument()).contains("\"autoAssignNewMenuItems\": {\"$literal\": true}");
        verifyNoInteractions(mutations);
    }

    @Test
    void checksNamesReservedBySoftDeletedBranches() {
        when(mongo.exists(any(Query.class), eq(Branch.class))).thenAnswer(invocation ->
                !invocation.<Query>getArgument(0).getQueryObject().containsKey("isDeleted"));

        assertNameConflict("Archived");
        assertThat(duplicateQuery()).doesNotContainKey("isDeleted");
    }

    @Test
    void doesNotTreatANameAsUnchangedWhenAnotherWriterRenamedTheBranchBeforeLockAcquisition() {
        when(tenants.requireBranch(BRANCH_ID)).thenReturn(branch("Danang"), branch("Hue"));
        when(mongo.exists(any(Query.class), eq(Branch.class))).thenReturn(true);

        assertNameConflict("Danang");
        verify(lease).close();
    }

    private BranchResponse<String> updateName(String name) {
        return service.update(BRANCH_ID, new BranchRequest(name, null, null, null, null));
    }

    private void assertNameConflict(String name) {
        assertThatThrownBy(() -> updateName(name)).isInstanceOfSatisfying(ApiException.class, error -> {
            assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(error.getErrorCode()).isEqualTo("DUPLICATE_BRANCH");
            assertThat(error.getMessage()).isEqualTo("A branch already has this name.");
        });
    }

    private void returnUpdatedBranch(String name) {
        when(mongo.findAndModify(any(Query.class), any(UpdateDefinition.class), any(FindAndModifyOptions.class),
                eq(Branch.class))).thenReturn(branch(name));
    }

    private Document duplicateQuery() {
        var filter = ArgumentCaptor.forClass(Query.class);
        verify(mongo).exists(filter.capture(), eq(Branch.class));
        return filter.getValue().getQueryObject();
    }

    private String updateDocument() {
        var update = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongo).findAndModify(any(Query.class), update.capture(), any(FindAndModifyOptions.class), eq(Branch.class));
        return update.getValue().getUpdateObject().toJson();
    }

    private static Branch branch(String name) {
        Branch branch = new Branch();
        branch.setId(BRANCH_ID);
        branch.setRestaurantId(RESTAURANT_ID);
        branch.setName(name);
        return branch;
    }
}
