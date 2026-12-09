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
 * - MANAGER / STAFF / KDS: chi nhanh phai la chi nhanh duoc gan cho minh.
 */
@Component
@RequiredArgsConstructor
public class BranchAccess {
    private final BranchRepository branchRepository;

    public Branch check(AuthUser me, String branchId) {
        Branch branch = branchRepository.findById(branchId)
                .filter(b -> !Boolean.TRUE.equals(b.getIsDeleted()))
                .orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found"));

        boolean allowed = me.role() == Role.OWNER
                ? branch.getRestaurantId().equals(me.restaurantId())
                : branchId.equals(me.branchId());
        if (!allowed) {
            throw ApiException.forbidden("Ban khong thuoc chi nhanh nay.");
        }
        return branch;
    }
}
