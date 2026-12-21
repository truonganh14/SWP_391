package com.dineaura.order;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Kiem tra nguoi dang nhap co duoc thao tac tren chi nhanh nay khong.
 * - OWNER: chi nhanh phai thuoc nha hang cua minh.
 * - MANAGER: nam trong Branch.managerIds cua chi nhanh (MANAGER khong co User.branchId).
 * - STAFF / KDS: chi nhanh phai la chi nhanh duoc gan cho minh (User.branchId).
 */
@Component
@RequiredArgsConstructor
public class BranchAccess {
    private final BranchRepository branchRepository;

    // Kiem tra quyen chi nhanh: Staff/KDS/Manager chi chi nhanh duoc gan, Owner chi nha hang minh
    public Branch check(AuthUser me, String branchId) {
        Branch branch = branchRepository.findById(branchId)
                .filter(b -> !Boolean.TRUE.equals(b.getIsDeleted()))
                .orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found"));

        boolean sameRestaurant = branch.getRestaurantId() != null && branch.getRestaurantId().equals(me.restaurantId());
        boolean allowed = switch (me.role()) {
            case OWNER -> sameRestaurant;
            case MANAGER -> sameRestaurant && branch.getManagerIds() != null && branch.getManagerIds().contains(me.id());
            case STAFF, KDS -> branchId.equals(me.branchId());
            default -> false;
        };
        if (!allowed) {
            throw ApiException.forbidden("Ban khong thuoc chi nhanh nay.");
        }
        return branch;
    }
}
