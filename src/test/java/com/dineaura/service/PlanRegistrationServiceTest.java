package com.dineaura.service;

import com.dineaura.dto.request.RegisterPlanRequest;
import com.dineaura.dto.request.ReviewRequest;
import com.dineaura.dto.response.RegistrationView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Plan;
import com.dineaura.model.PlanRegistration;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.enums.Role;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.repository.PlanRegistrationRepository;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.security.AuthUser;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanRegistrationServiceTest {
    @Mock PlanRegistrationRepository registrationRepository;
    @Mock RestaurantRepository restaurantRepository;
    @Mock UserRepository userRepository;
    @Mock PlanService planService;
    @Mock BranchService branchService;
    @Mock SubscriptionService subscriptionService;
    @Mock PlanPaymentService paymentService;
    @Mock MongoTemplate mongoTemplate;
    @Mock RealtimeNotifier notifier;
    @InjectMocks PlanRegistrationService service;

    final String ownerId = new ObjectId().toHexString();
    final String restaurantId = new ObjectId().toHexString();
    final String planId = new ObjectId().toHexString();
    final AuthUser owner = new AuthUser(ownerId, "o@x.com", "Owner", Role.OWNER, restaurantId, null);
    final AuthUser admin = new AuthUser(new ObjectId().toHexString(), "a@x.com", "Admin", Role.ADMIN, null, null);

    Restaurant restaurant;
    Plan plan;

    @BeforeEach
    void setUp() {
        restaurant = new Restaurant();
        restaurant.setId(restaurantId);
        restaurant.setName("Quan A");
        restaurant.setStatus(Restaurant.STATUS_ACTIVE);
        when(restaurantRepository.findById(restaurantId)).thenReturn(Optional.of(restaurant));

        plan = new Plan();
        plan.setId(planId);
        plan.setName("Pro");
        plan.setPrice(500_000);
        plan.setDurationDays(30);
        plan.setMaxBranches(3);
        when(planService.getAvailable(planId)).thenReturn(plan);

        when(registrationRepository.save(any(PlanRegistration.class))).thenAnswer(inv -> inv.getArgument(0));
        when(branchService.countByRestaurant(restaurantId)).thenReturn(1L);
    }

    private PlanRegistration pendingRegistration() {
        PlanRegistration reg = new PlanRegistration();
        reg.setId(new ObjectId().toHexString());
        reg.setRestaurantId(restaurantId);
        reg.setOwnerId(ownerId);
        reg.setPlan(com.dineaura.model.PlanSnapshot.of(plan));
        when(registrationRepository.findById(reg.getId())).thenReturn(Optional.of(reg));
        // Gia lap thao tac nguyen tu "pending -> approved" cua MongoDB: chi thanh cong khi yeu cau con pending.
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(PlanRegistration.class))).thenAnswer(inv -> {
            if (!reg.pending()) return null;
            Document set = (Document) ((Update) inv.getArgument(1)).getUpdateObject().get("$set");
            reg.setStatus((String) set.get("status"));
            reg.setReviewedBy(set.get("reviewedBy").toString());
            reg.setReviewedAt((Instant) set.get("reviewedAt"));
            if (set.containsKey("reviewNote")) reg.setReviewNote((String) set.get("reviewNote"));
            return reg;
        });
        return reg;
    }

    private static String errorCode(Throwable t) {
        return ((ApiException) t).getErrorCode();
    }

    // ---- Owner gui yeu cau ----

    @Test
    void submitCreatesPendingRequestWithPlanSnapshot() {
        RegistrationView view = service.submit(owner, new RegisterPlanRequest(planId, "  Cho mo som  "));

        assertThat(view.status()).isEqualTo("pending");
        assertThat(view.note()).isEqualTo("Cho mo som");
        assertThat(view.plan().getName()).isEqualTo("Pro");
        assertThat(view.plan().getPrice()).isEqualTo(500_000);
        assertThat(view.plan().getPlanId()).isEqualTo(planId);
    }

    @Test
    void submitWithoutRestaurantIsRejected() {
        AuthUser noRestaurant = new AuthUser(ownerId, "o@x.com", "Owner", Role.OWNER, null, null);

        assertThatThrownBy(() -> service.submit(noRestaurant, new RegisterPlanRequest(planId, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("RESTAURANT_REQUIRED"));
    }

    @Test
    void submitIsRejectedWhileAnotherRequestIsPending() {
        when(registrationRepository.existsByRestaurantIdAndStatus(restaurantId, "pending")).thenReturn(true);

        assertThatThrownBy(() -> service.submit(owner, new RegisterPlanRequest(planId, null)))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("REGISTRATION_PENDING"));
        verify(registrationRepository, never()).save(any());
    }

    @Test
    void submitIsRejectedWhenRestaurantHasMoreBranchesThanThePlanAllows() {
        when(branchService.countByRestaurant(restaurantId)).thenReturn(4L);

        assertThatThrownBy(() -> service.submit(owner, new RegisterPlanRequest(planId, null)))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("PLAN_LIMIT_EXCEEDED"));
    }

    @Test
    void submitIsAllowedForUnlimitedPlanRegardlessOfBranchCount() {
        plan.setMaxBranches(null);
        when(branchService.countByRestaurant(restaurantId)).thenReturn(50L);

        assertThat(service.submit(owner, new RegisterPlanRequest(planId, null)).status()).isEqualTo("pending");
    }

    @Test
    void lockedRestaurantCannotRegister() {
        restaurant.setStatus("inactive");

        assertThatThrownBy(() -> service.submit(owner, new RegisterPlanRequest(planId, null)))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("RESTAURANT_INACTIVE"));
    }

    @Test
    void ownerCanCancelOwnPendingRequestOnly() {
        PlanRegistration reg = pendingRegistration();
        when(registrationRepository.findByIdAndOwnerId(reg.getId(), ownerId)).thenReturn(Optional.of(reg));

        assertThat(service.cancel(owner, reg.getId()).status()).isEqualTo("cancelled");

        // da huy roi -> khong huy lai duoc
        assertThatThrownBy(() -> service.cancel(owner, reg.getId()))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("REGISTRATION_NOT_PENDING"));
        // yeu cau cua owner khac -> coi nhu khong ton tai
        String other = new ObjectId().toHexString();
        assertThatThrownBy(() -> service.cancel(new AuthUser(other, "x", "x", Role.OWNER, restaurantId, null),
                reg.getId()))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("REGISTRATION_NOT_FOUND"));
    }

    // ---- Super Admin duyet / tu choi ----

    @Test
    void approveActivatesSubscriptionAndRecordsThePayment() {
        PlanRegistration reg = pendingRegistration();
        Subscription sub = new Subscription();
        sub.setId(new ObjectId().toHexString());
        when(subscriptionService.activate(reg)).thenReturn(sub);

        RegistrationView view = service.approve(admin, reg.getId(),
                new ReviewRequest("OK", "bank_transfer", "FT123"));

        assertThat(view.status()).isEqualTo("approved");
        assertThat(view.subscriptionId()).isEqualTo(sub.getId());
        assertThat(view.reviewNote()).isEqualTo("OK");
        assertThat(view.reviewedAt()).isNotNull();
        assertThat(reg.getReviewedBy()).isEqualTo(admin.id());
        verify(paymentService).record(reg, sub, "bank_transfer", "FT123", admin);
        // Nha hang chi co active / inactive nen duyet goi khong dong vao trang thai nha hang.
        verify(restaurantRepository, never()).save(any());
    }

    @Test
    void approveWithoutBodyStillWorks() {
        PlanRegistration reg = pendingRegistration();
        Subscription sub = new Subscription();
        when(subscriptionService.activate(reg)).thenReturn(sub);

        assertThat(service.approve(admin, reg.getId(), null).status()).isEqualTo("approved");
        verify(paymentService).record(reg, sub, null, null, admin);
    }

    @Test
    void approveRefusesLockedRestaurantAndCreatesNothing() {
        restaurant.setStatus("inactive");
        PlanRegistration reg = pendingRegistration();

        assertThatThrownBy(() -> service.approve(admin, reg.getId(), null))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("RESTAURANT_INACTIVE"));
        verify(subscriptionService, never()).activate(any());
        verify(paymentService, never()).record(any(), any(), any(), any(), any());
        assertThat(reg.getStatus()).isEqualTo("pending");
    }

    @Test
    void approveRechecksBranchLimitAgainstTheRequestedPlan() {
        PlanRegistration reg = pendingRegistration();
        when(branchService.countByRestaurant(restaurantId)).thenReturn(9L);

        assertThatThrownBy(() -> service.approve(admin, reg.getId(), null))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("PLAN_LIMIT_EXCEEDED"));
        verify(subscriptionService, never()).activate(any());
    }

    @Test
    void approveUsesSnapshotNotTheCurrentPlan() {
        PlanRegistration reg = pendingRegistration();
        when(subscriptionService.activate(reg)).thenReturn(new Subscription());
        // Admin sua goi sau khi Owner gui yeu cau: thong tin da dang ky khong doi.
        plan.setPrice(1);
        plan.setMaxBranches(1);

        RegistrationView view = service.approve(admin, reg.getId(), null);

        assertThat(view.plan().getPrice()).isEqualTo(500_000);
        assertThat(view.plan().getMaxBranches()).isEqualTo(3);
    }

    @Test
    void approveTwiceIsRejected() {
        PlanRegistration reg = pendingRegistration();
        when(subscriptionService.activate(reg)).thenReturn(new Subscription());
        service.approve(admin, reg.getId(), null);

        assertThatThrownBy(() -> service.approve(admin, reg.getId(), null))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("REGISTRATION_NOT_PENDING"));
        verify(subscriptionService, times(1)).activate(any());
        verify(paymentService, times(1)).record(any(), any(), any(), any(), any());
    }

    @Test
    void losingTheApprovalRaceCreatesNoSecondSubscriptionOrPayment() {
        PlanRegistration reg = pendingRegistration();
        // Admin khac vua duyet: luc doc yeu cau con pending nhung thao tac nguyen tu tra ve null.
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(PlanRegistration.class))).thenReturn(null);

        assertThatThrownBy(() -> service.approve(admin, reg.getId(), null))
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo("REGISTRATION_NOT_PENDING"));
        verify(subscriptionService, never()).activate(any());
        verify(paymentService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void failedActivationReturnsTheRequestToPending() {
        PlanRegistration reg = pendingRegistration();
        when(subscriptionService.activate(reg)).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.approve(admin, reg.getId(), null))
                .isInstanceOf(IllegalStateException.class);

        // yeu cau duoc tra ve pending de Admin thu lai; khong ghi nhan thanh toan
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(PlanRegistration.class));
        verify(paymentService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void rejectStoresReasonAndLeavesRestaurantAlone() {
        PlanRegistration reg = pendingRegistration();

        RegistrationView view = service.reject(admin, reg.getId(), "  Thieu thong tin  ");

        assertThat(view.status()).isEqualTo("rejected");
        assertThat(view.reviewNote()).isEqualTo("Thieu thong tin");
        assertThat(restaurant.getStatus()).isEqualTo("active");
        verify(subscriptionService, never()).activate(any());
        verify(paymentService, never()).record(any(), any(), any(), any(), any());
    }

    // ---- mua theo so thang (/api/subscriptions/buy) va thong bao realtime ----

    @Test
    void submitWithMonthsScalesTheSnapshotPriceAndDuration() {
        RegistrationView view = service.submit(owner, new RegisterPlanRequest(planId, "Mua 3 thang"), 3);

        assertThat(view.plan().getPrice()).isEqualTo(1_500_000);   // 500k / 30 ngay -> 500k moi thang x 3
        assertThat(view.plan().getDurationDays()).isEqualTo(90);
        assertThat(plan.getPrice()).isEqualTo(500_000);            // goi goc khong bi sua
        assertThat(plan.getDurationDays()).isEqualTo(30);
    }

    @Test
    void submitWithoutMonthsKeepsThePlanAsIs() {
        RegistrationView view = service.submit(owner, new RegisterPlanRequest(planId, null), null);

        assertThat(view.plan().getPrice()).isEqualTo(500_000);
        assertThat(view.plan().getDurationDays()).isEqualTo(30);
    }

    @Test
    void approveTellsTheOwnersOfThatRestaurantThatTheSubscriptionWasPurchased() {
        PlanRegistration reg = pendingRegistration();
        Subscription sub = new Subscription();
        sub.setId(new ObjectId().toHexString());
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        sub.setStartDate(start);
        sub.setEndDate(start.plusSeconds(30L * 86_400));
        when(subscriptionService.activate(reg)).thenReturn(sub);

        service.approve(admin, reg.getId(), null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Map<String, Object>> payload = ArgumentCaptor.forClass(java.util.Map.class);
        verify(notifier).emit(eq(SocketEvents.SUBSCRIPTION_PURCHASED), payload.capture(),
                eq(SocketRooms.restaurantRole(Role.OWNER, restaurantId)));
        assertThat(payload.getValue()).containsEntry("subscriptionId", planId)   // id cua GOI
                .containsEntry("subscriptionPurchasedDate", start)
                .containsEntry("subscriptionExpireTime", start.plusSeconds(30L * 86_400));
    }

    @Test
    void rejectDoesNotAnnounceAPurchase() {
        PlanRegistration reg = pendingRegistration();

        service.reject(admin, reg.getId(), "Khong hop le");

        verifyNoInteractions(notifier);
    }
}
