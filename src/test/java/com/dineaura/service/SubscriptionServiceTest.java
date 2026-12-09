package com.dineaura.service;

import com.dineaura.model.PlanRegistration;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Subscription;
import com.dineaura.repository.SubscriptionRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SubscriptionServiceTest {
    @Mock SubscriptionRepository repository;
    @Mock MongoTemplate mongoTemplate;

    SubscriptionService service;

    final String restaurantId = new ObjectId().toHexString();
    final String planA = new ObjectId().toHexString();
    final String planB = new ObjectId().toHexString();

    @BeforeEach
    void setUp() {
        service = new SubscriptionService(repository, mongoTemplate);
        when(repository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private PlanRegistration registrationFor(String planId, int days) {
        PlanSnapshot plan = new PlanSnapshot();
        plan.setPlanId(planId);
        plan.setName("Plan " + planId.substring(20));
        plan.setDurationDays(days);
        PlanRegistration reg = new PlanRegistration();
        reg.setId(new ObjectId().toHexString());
        reg.setRestaurantId(restaurantId);
        reg.setOwnerId(new ObjectId().toHexString());
        reg.setPlan(plan);
        return reg;
    }

    private Subscription existing(String planId, Instant end) {
        PlanSnapshot plan = new PlanSnapshot();
        plan.setPlanId(planId);
        plan.setDurationDays(30);
        Subscription s = new Subscription();
        s.setRestaurantId(restaurantId);
        s.setPlan(plan);
        s.setStartDate(end.minus(30, ChronoUnit.DAYS));
        s.setEndDate(end);
        return s;
    }

    @Test
    void firstActivationRunsForTheDurationOfThePlan() {
        when(repository.findByRestaurantIdAndStatus(restaurantId, "active")).thenReturn(List.of());
        PlanRegistration reg = registrationFor(planA, 30);

        Subscription created = service.activate(reg);

        assertThat(created.getStatus()).isEqualTo("active");
        assertThat(created.getRegistrationId()).isEqualTo(reg.getId());
        assertThat(created.getPlan().getPlanId()).isEqualTo(planA);
        assertThat(Duration.between(created.getStartDate(), created.getEndDate())).isEqualTo(Duration.ofDays(30));
        assertThat(created.getStartDate()).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS));
    }

    @Test
    void renewingTheSamePlanAddsToTheRemainingTime() {
        Subscription current = existing(planA, Instant.now().plus(10, ChronoUnit.DAYS));
        when(repository.findByRestaurantIdAndStatus(restaurantId, "active")).thenReturn(List.of(current));

        Subscription created = service.activate(registrationFor(planA, 30));

        // 10 ngay con lai + 30 ngay moi
        assertThat(created.getEndDate())
                .isCloseTo(Instant.now().plus(40, ChronoUnit.DAYS), within(5, ChronoUnit.SECONDS));
        assertThat(current.getStatus()).isEqualTo("replaced");
    }

    @Test
    void switchingToAnotherPlanStartsFreshAndReplacesTheOldOne() {
        Subscription current = existing(planA, Instant.now().plus(10, ChronoUnit.DAYS));
        when(repository.findByRestaurantIdAndStatus(restaurantId, "active")).thenReturn(List.of(current));

        Subscription created = service.activate(registrationFor(planB, 365));

        assertThat(created.getEndDate())
                .isCloseTo(Instant.now().plus(365, ChronoUnit.DAYS), within(5, ChronoUnit.SECONDS));
        assertThat(current.getStatus()).isEqualTo("replaced");
    }

    @Test
    void anOldSubscriptionThatAlreadyRanOutIsMarkedExpiredNotRenewed() {
        Subscription lapsed = existing(planA, Instant.now().minus(2, ChronoUnit.DAYS));
        when(repository.findByRestaurantIdAndStatus(restaurantId, "active")).thenReturn(List.of(lapsed));

        Subscription created = service.activate(registrationFor(planA, 30));

        // het han tu truoc -> khong cong don, tinh tu bay gio
        assertThat(created.getEndDate())
                .isCloseTo(Instant.now().plus(30, ChronoUnit.DAYS), within(5, ChronoUnit.SECONDS));
        assertThat(lapsed.getStatus()).isEqualTo("expired");
    }

    @Test
    void newSubscriptionIsSavedBeforeTheOldOneIsRetired() {
        Subscription current = existing(planA, Instant.now().plus(10, ChronoUnit.DAYS));
        when(repository.findByRestaurantIdAndStatus(restaurantId, "active")).thenReturn(List.of(current));

        service.activate(registrationFor(planB, 30));

        ArgumentCaptor<Subscription> saved = ArgumentCaptor.forClass(Subscription.class);
        verify(repository, atLeastOnce()).save(saved.capture());
        // Lan luu dau tien phai la subscription moi (active), de loi giua chung khong lam mat goi.
        assertThat(saved.getAllValues().get(0).getPlan().getPlanId()).isEqualTo(planB);
        assertThat(saved.getAllValues().get(0).getStatus()).isEqualTo("active");
    }

    @Test
    void effectiveStatusTurnsExpiredWhenTheEndDatePassed() {
        Instant now = Instant.now();
        Subscription running = existing(planA, now.plus(1, ChronoUnit.DAYS));
        Subscription lapsed = existing(planA, now.minus(1, ChronoUnit.DAYS));

        assertThat(running.effectiveStatus(now)).isEqualTo("active");
        assertThat(running.currentlyActive(now)).isTrue();
        assertThat(lapsed.effectiveStatus(now)).isEqualTo("expired");
        assertThat(lapsed.currentlyActive(now)).isFalse();

        lapsed.setStatus("replaced");
        assertThat(lapsed.effectiveStatus(now)).isEqualTo("replaced");
    }
}
