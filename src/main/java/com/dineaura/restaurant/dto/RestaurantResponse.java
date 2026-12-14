package com.dineaura.restaurant.dto;

import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public record RestaurantResponse(
        String id, String name, String slug, String logoLink, String ownerId, RestaurantStatus status,
        Settings settings, BankAccountSummary defaultBankAccount, int numberOfBranches, int visibleBranchCount,
        Integer branchLimit, boolean usedTrial,
        String subscriptionId, Instant subscriptionExpireTime, Instant subscriptionPurchasedDate,
        Instant createdAt, Instant updatedAt) {

    @JsonProperty("_id")
    public String idAlias() {
        return id;
    }

    public static RestaurantResponse from(Restaurant restaurant, int visibleBranchCount, Integer branchLimit) {
        var bank = restaurant.getDefaultBankAccount();
        var settings = restaurant.getSettings();
        return new RestaurantResponse(restaurant.getId(), restaurant.getName(), restaurant.getSlug(),
                restaurant.getLogoLink(), restaurant.getOwnerId(), restaurant.getStatus(),
                settings == null ? null : new Settings(settings.getCurrency(), settings.getTimezone(),
                        settings.getTaxRate()),
                bank == null ? null : new BankAccountSummary(bank.getBankName(), bank.getAccountName()),
                restaurant.getNumberOfBranches() == null ? 0 : restaurant.getNumberOfBranches(),
                visibleBranchCount,
                branchLimit, Boolean.TRUE.equals(restaurant.getUsedTrial()), restaurant.getSubscriptionId(),
                restaurant.getSubscriptionExpireTime(), restaurant.getSubscriptionPurchasedDate(),
                restaurant.getCreatedAt(), restaurant.getUpdatedAt());
    }

    public record Settings(String currency, String timezone, Number taxRate) {}

    public record BankAccountSummary(String bankName, String accountName) {}
}
