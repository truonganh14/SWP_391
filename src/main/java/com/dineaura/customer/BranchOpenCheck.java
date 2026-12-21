package com.dineaura.customer;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Kiem tra chung cho moi API khach: chi nhanh ton tai, dang hoat dong, nha hang dang active. */
@Component
@RequiredArgsConstructor
public class BranchOpenCheck {
    private final BranchRepository branchRepository;
    private final RestaurantRepository restaurantRepository;

    // Kiem tra chi nhanh ton tai va dang hoat dong (chi nhanh dong cua -> chan khach)
    public Branch activeBranch(String branchId) {
        Branch branch = branchRepository.findById(branchId)
                .filter(b -> !Boolean.TRUE.equals(b.getIsDeleted()))
                .orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found!"));
        if (!Boolean.TRUE.equals(branch.getIsActive())) {
            throw ApiException.badRequest("BRANCH_NOT_ACTIVE", "Branch is not active!");
        }
        Restaurant restaurant = branch.getRestaurantId() == null ? null
                : restaurantRepository.findById(branch.getRestaurantId()).orElse(null);
        if (restaurant == null || !restaurant.active()) {
            throw ApiException.badRequest("RESTAURANT_NOT_ACTIVE", "Restaurant is not active!");
        }
        return branch;
    }

    /** Phien khach dang ngoi ban: nha hang bi khoa thi moi API cua phien deu bi chan (nha hang con ton tai moi kiem tra). */
    public void requireRestaurantActive(String restaurantId) {
        Restaurant restaurant = restaurantId == null ? null : restaurantRepository.findById(restaurantId).orElse(null);
        if (restaurant != null && !restaurant.active()) {
            throw ApiException.badRequest("RESTAURANT_NOT_ACTIVE", "Restaurant is not active!");
        }
    }

    /** Nhu activeBranch, them dieu kien chi nhanh thuoc dung nha hang tren URL. */
    public Branch activeBranchOf(String restaurantId, String branchId) {
        Branch branch = activeBranch(branchId);
        if (!restaurantId.equals(branch.getRestaurantId())) {
            throw ApiException.notFound("BRANCH_NOT_FOUND", "Branch not found!");
        }
        return branch;
    }
}
