package com.dineaura.branch;

import com.dineaura.common.BankAccount;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;

public record BranchResponse<T>(
        String id, @JsonProperty("_id") String legacyId, String restaurantId, List<T> managerIds,
        String name, String address, String phone, List<OpeningHour> openningHours,
        BankSummary customBankAccount, Boolean isActive, Boolean isDeleted, Boolean isSeed,
        Boolean autoAssignNewMenuItems, Instant createdAt, Instant updatedAt) {

    static <T> BranchResponse<T> from(Branch branch, List<T> managers) {
        BankAccount bank = branch.getCustomBankAccount();
        return new BranchResponse<>(branch.getId(), branch.getId(), branch.getRestaurantId(), managers,
                branch.getName(), branch.getAddress(), branch.getPhone(), branch.getOpenningHours(),
                bank == null ? null : new BankSummary(bank.getBankName(), bank.getAccountName()),
                branch.getIsActive(), branch.getIsDeleted(), branch.getIsSeed(),
                Boolean.TRUE.equals(branch.getAutoAssignNewMenuItems()), branch.getCreatedAt(),
                branch.getUpdatedAt());
    }

    public record BankSummary(String bankName, String accountName) {}

    public record Manager(@JsonProperty("_id") String id, String name, String phone, Role role) {
        static Manager from(User user) {
            return new Manager(user.getId(), user.getName(), user.getPhone(), user.getRole());
        }
    }
}
