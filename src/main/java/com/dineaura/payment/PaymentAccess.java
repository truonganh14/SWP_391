package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
@RequiredArgsConstructor
class PaymentAccess {
    private final BranchRepository branches;
    private final RestaurantRepository restaurants;

    Restaurant restaurant(AuthUser user) {
        if (!user.is(Role.OWNER, Role.MANAGER, Role.STAFF) || user.restaurantId() == null) {
            throw ApiException.forbidden("Tài khoản chưa được cấp quyền thanh toán.");
        }
        return restaurants.findById(user.restaurantId())
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Không tìm thấy nhà hàng."));
    }

    Branch branch(AuthUser user, String id) {
        Restaurant restaurant = restaurant(user);
        if (!user.is(Role.OWNER) && !Objects.equals(user.branchId(), id)) {
            throw ApiException.forbidden("Bạn chỉ được thao tác tại chi nhánh được phân công.");
        }
        return branches.findById(id).filter(b -> restaurant.getId().equals(b.getRestaurantId()))
                .orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh."));
    }
}
