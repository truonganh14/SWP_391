package com.dineaura.service;

import com.dineaura.dto.request.BranchRequest;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Branch;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.BranchRepository;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.security.AuthUser;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BranchServiceTest {
    @Mock BranchRepository branchRepository;
    @Mock RestaurantRepository restaurantRepository;
    @Mock SubscriptionService subscriptionService;
    @Mock MongoTemplate mongoTemplate;

    BranchService service;

    final String restaurantId = new ObjectId().toHexString();
    final AuthUser owner = new AuthUser(new ObjectId().toHexString(), "o@x.com", "Owner", Role.OWNER,
            restaurantId, null);
    final BranchRequest request = new BranchRequest("  Chi nhanh 1 ", " 1 Le Loi ", "0900000000",
            List.of(new BranchRequest.OpeningHourRequest("Monday", "08:00", "22:00")));

    Restaurant restaurant;

    @BeforeEach
    void setUp() {
        service = new BranchService(branchRepository, restaurantRepository, subscriptionService, mongoTemplate);
        restaurant = new Restaurant();
        restaurant.setId(restaurantId);
        restaurant.setStatus("pending");
        when(restaurantRepository.findById(restaurantId)).thenReturn(Optional.of(restaurant));
        when(branchRepository.save(any(Branch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(subscriptionService.findCurrent(restaurantId)).thenReturn(Optional.empty());
    }

    private void withPlanLimit(Integer maxBranches, long existingBranches) {
        PlanSnapshot plan = new PlanSnapshot();
        plan.setName("Basic");
        plan.setMaxBranches(maxBranches);
        Subscription sub = new Subscription();
        sub.setPlan(plan);
        when(subscriptionService.findCurrent(restaurantId)).thenReturn(Optional.of(sub));
        when(mongoTemplate.count(any(Query.class), eq(Branch.class))).thenReturn(existingBranches);
    }

    @Test
    void ownerCanCreateBranchBeforeAnyPlanIsActive() {
        Branch created = service.create(owner, request);

        assertThat(created.getRestaurantId()).isEqualTo(restaurantId);
        assertThat(created.getName()).isEqualTo("Chi nhanh 1");
        assertThat(created.getAddress()).isEqualTo("1 Le Loi");
        assertThat(created.getIsActive()).isTrue();
        assertThat(created.getOpeningHours()).hasSize(1);
        assertThat(created.getOpeningHours().get(0).getOpenTime()).isEqualTo("08:00");
    }

    @Test
    void creationStopsAtThePlanBranchLimit() {
        withPlanLimit(2, 2);

        assertThatThrownBy(() -> service.create(owner, request))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("PLAN_LIMIT_EXCEEDED"));
        verify(branchRepository, never()).save(any());
    }

    @Test
    void creationIsAllowedBelowTheLimitOrWhenUnlimited() {
        withPlanLimit(3, 2);
        assertThat(service.create(owner, request)).isNotNull();

        withPlanLimit(null, 100);
        assertThat(service.create(owner, request)).isNotNull();
    }

    @Test
    void lockedRestaurantCannotAddBranches() {
        restaurant.setStatus("inactive");

        assertThatThrownBy(() -> service.create(owner, request))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("RESTAURANT_INACTIVE"));
    }

    @Test
    void ownerWithoutRestaurantCannotCreateBranch() {
        AuthUser none = new AuthUser(owner.id(), "o@x.com", "Owner", Role.OWNER, null, null);

        assertThatThrownBy(() -> service.create(none, request))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("RESTAURANT_REQUIRED"));
    }

    @Test
    void ownerCannotReadOrEditABranchOfAnotherRestaurant() {
        Branch foreign = new Branch();
        foreign.setId(new ObjectId().toHexString());
        foreign.setRestaurantId(new ObjectId().toHexString());
        when(branchRepository.findById(foreign.getId())).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.getMine(owner, foreign.getId()))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("BRANCH_NOT_FOUND"));
        assertThatThrownBy(() -> service.updateMine(owner, foreign.getId(), request))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("BRANCH_NOT_FOUND"));
        verify(branchRepository, never()).save(any());
    }

    @Test
    void updateKeepsOpeningHoursWhenNoneAreSent() {
        Branch mine = new Branch();
        mine.setId(new ObjectId().toHexString());
        mine.setRestaurantId(restaurantId);
        Branch.OpeningHour oh = new Branch.OpeningHour();
        oh.setDayOfWeek("Friday");
        mine.setOpeningHours(List.of(oh));
        when(branchRepository.findById(mine.getId())).thenReturn(Optional.of(mine));

        Branch updated = service.updateMine(owner, mine.getId(),
                new BranchRequest("Moi", "Dia chi moi", null, null));

        assertThat(updated.getName()).isEqualTo("Moi");
        assertThat(updated.getOpeningHours()).hasSize(1);
        assertThat(updated.getOpeningHours().get(0).getDayOfWeek()).isEqualTo("Friday");
    }
}
