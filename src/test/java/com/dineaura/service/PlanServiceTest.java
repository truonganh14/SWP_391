package com.dineaura.service;

import com.dineaura.dto.request.PlanRequest;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Plan;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.repository.PlanRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanServiceTest {
    @Mock PlanRepository repository;
    PlanService service;

    final String id = new ObjectId().toHexString();

    @BeforeEach
    void setUp() {
        service = new PlanService(repository);
        when(repository.save(any(Plan.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static PlanRequest request(String name) {
        return new PlanRequest(name, " Mo ta ", 299_000L, "vnd", 30, List.of(" 3 chi nhanh ", "Bao cao"),
                Set.of("kds", "Reports"), 3, null, 20, null);
    }

    private Plan stored(boolean active) {
        Plan p = new Plan();
        p.setId(id);
        p.setName("Basic");
        p.setIsActive(active);
        when(repository.findByIdAndIsDeletedFalse(id)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void createTrimsAndNormalisesFields() {
        Plan p = service.create(request("  Pro  "));

        assertThat(p.getName()).isEqualTo("Pro");
        assertThat(p.getDescription()).isEqualTo("Mo ta");
        assertThat(p.getCurrency()).isEqualTo("VND");
        assertThat(p.getPrice()).isEqualTo(299_000);
        assertThat(p.getDurationDays()).isEqualTo(30);
        assertThat(p.getFeatures()).containsExactly("3 chi nhanh", "Bao cao");
        assertThat(p.getPermissions()).containsExactlyInAnyOrder("KDS", "REPORTS");   // luon IN HOA
        assertThat(p.getMaxBranches()).isEqualTo(3);
        assertThat(p.getMaxTables()).isNull();   // null = khong gioi han
        assertThat(p.getMaxStaff()).isEqualTo(20);
        assertThat(p.getIsActive()).isTrue();    // mac dinh mo ban
    }

    @Test
    void createRejectsDuplicateNameIgnoringCase() {
        when(repository.existsByNameIgnoreCaseAndIsDeletedFalse("pro")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request("pro")))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("PLAN_NAME_EXISTS"));
        verify(repository, never()).save(any());
    }

    @Test
    void updateMayKeepItsOwnNameButNotTakeAnotherPlansName() {
        stored(true);
        assertThat(service.update(id, request("Basic")).getPrice()).isEqualTo(299_000);

        when(repository.existsByNameIgnoreCaseAndIsDeletedFalseAndIdNot("Pro", id)).thenReturn(true);
        assertThatThrownBy(() -> service.update(id, request("Pro")))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("PLAN_NAME_EXISTS"));
    }

    @Test
    void ownersOnlySeeAvailablePlans() {
        stored(false);

        assertThatThrownBy(() -> service.getAvailable(id))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("PLAN_NOT_AVAILABLE"));
        // Super Admin van xem duoc goi dang tat
        assertThat(service.getById(id).getName()).isEqualTo("Basic");
    }

    @Test
    void deleteIsSoftAndClosesThePlan() {
        Plan p = stored(true);

        service.delete(id);

        assertThat(p.getIsDeleted()).isTrue();
        assertThat(p.getIsActive()).isFalse();
        verify(repository).save(p);
    }

    @Test
    void unknownOrMalformedIdIsAnError() {
        when(repository.findByIdAndIsDeletedFalse(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(id))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("PLAN_NOT_FOUND"));
        assertThatThrownBy(() -> service.getById("not-an-object-id"))
                .satisfies(e -> assertThat(((ApiException) e).getErrorCode()).isEqualTo("INVALID_ID"));
    }

    @Test
    void snapshotCopiesThePlanSoLaterEditsDoNotChangeIt() {
        Plan p = service.create(request("Pro"));
        p.setId(id);

        PlanSnapshot snapshot = PlanSnapshot.of(p);
        p.setPrice(1);
        p.getFeatures().add("moi them");
        p.getPermissions().add("ONLINE_PAYMENT");

        assertThat(snapshot.getPlanId()).isEqualTo(id);
        assertThat(snapshot.getPrice()).isEqualTo(299_000);
        assertThat(snapshot.getFeatures()).hasSize(2);
        assertThat(snapshot.getPermissions()).containsExactlyInAnyOrder("KDS", "REPORTS");
        assertThat(snapshot.hasPermission("kds")).isTrue();              // khong phan biet hoa thuong
        assertThat(snapshot.hasPermission("ONLINE_PAYMENT")).isFalse();  // them sau khi chup
    }
}
