package com.dineaura.order;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WF1/WF4 - quyen theo chi nhanh cua don hang va man bep: MANAGER duoc gan qua managerIds (khong co branchId). */
class BranchAccessTest {
    private final BranchRepository branches = mock(BranchRepository.class);
    private final BranchAccess access = new BranchAccess(branches);
    private Branch branch;

    @BeforeEach
    void branchExists() {
        branch = new Branch();
        branch.setId("b1");
        branch.setRestaurantId("r1");
        branch.setManagerIds(List.of("m1"));
        when(branches.findById("b1")).thenReturn(Optional.of(branch));
    }

    private static AuthUser user(String id, Role role, String restaurantId, String branchId) {
        return new AuthUser(id, id + "@x.test", id, role, restaurantId, branchId);
    }

    private static int status(Throwable t) {
        return ((ApiException) t).getStatus().value();
    }

    @Test
    void managerDuocGanQuaManagerIdsVaoDuocDonVaBep() {
        assertThat(access.check(user("m1", Role.MANAGER, "r1", null), "b1")).isSameAs(branch);
    }

    @Test
    void managerKhongDuocGanChiNhanhNayBiTuChoi403() {
        assertThatThrownBy(() -> access.check(user("m2", Role.MANAGER, "r1", null), "b1"))
                .satisfies(t -> assertThat(status(t)).isEqualTo(403));
    }

    @Test
    void managerCuaNhaHangKhacBiTuChoiDuNeuTrungId() {
        assertThatThrownBy(() -> access.check(user("m1", Role.MANAGER, "r2", null), "b1"))
                .satisfies(t -> assertThat(status(t)).isEqualTo(403));
    }

    @Test
    void ownerChiVaoChiNhanhCuaNhaHangMinh() {
        assertThat(access.check(user("o1", Role.OWNER, "r1", null), "b1")).isSameAs(branch);
        assertThatThrownBy(() -> access.check(user("o2", Role.OWNER, "r2", null), "b1"))
                .satisfies(t -> assertThat(status(t)).isEqualTo(403));
    }

    @Test
    void staffVaKdsChiVaoChiNhanhDuocGan() {
        assertThat(access.check(user("s1", Role.STAFF, "r1", "b1"), "b1")).isSameAs(branch);
        assertThat(access.check(user("k1", Role.KDS, "r1", "b1"), "b1")).isSameAs(branch);
        assertThatThrownBy(() -> access.check(user("s2", Role.STAFF, "r1", "b9"), "b1"))
                .satisfies(t -> assertThat(status(t)).isEqualTo(403));
        assertThatThrownBy(() -> access.check(user("s3", Role.STAFF, "r1", null), "b1"))
                .satisfies(t -> assertThat(status(t)).isEqualTo(403));
    }

    @Test
    void chiNhanhKhongTonTaiHoacDaXoaTra404() {
        when(branches.findById("gone")).thenReturn(Optional.empty());
        branch.setIsDeleted(true);

        assertThatThrownBy(() -> access.check(user("o1", Role.OWNER, "r1", null), "gone"))
                .satisfies(t -> assertThat(status(t)).isEqualTo(404));
        assertThatThrownBy(() -> access.check(user("o1", Role.OWNER, "r1", null), "b1"))
                .satisfies(t -> assertThat(status(t)).isEqualTo(404));
    }
}
