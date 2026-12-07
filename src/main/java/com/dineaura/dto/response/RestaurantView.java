package com.dineaura.dto.response;

import com.dineaura.model.Restaurant;
import com.dineaura.model.User;

import java.time.Instant;
import java.util.List;

/**
 * Nha hang kem chu so huu, so chi nhanh va goi dang hoat dong (null neu chua co goi).
 *
 * <p>Theo hop dong cua frontend chinh (backend Express cu): {@code numberOfBranches}, {@code subscriptionId} (id cua
 * GOI), {@code subscriptionPurchasedDate} / {@code subscriptionExpireTime} nam ngay tren nha hang;
 * {@code defaultBankAccount.cassoSecretToken} chi la gia tri che "********" (da cau hinh) chu khong bao gio la token
 * that; {@code paymentHistory} chi co khi Owner xem nha hang cua minh.
 */
public record RestaurantView(
        String _id,
        String id,
        String name,
        String slug,
        String logoLink,
        String status,
        Restaurant.Settings settings,
        BankAccountView defaultBankAccount,
        boolean cassoConfigured,
        OwnerRef owner,
        long branchCount,
        long numberOfBranches,
        SubscriptionView subscription,
        String subscriptionId,
        Instant subscriptionPurchasedDate,
        Instant subscriptionExpireTime,
        List<PlanPaymentView> paymentHistory,
        Instant createdAt,
        Instant updatedAt
) {
    public static RestaurantView of(Restaurant r, User owner, long branchCount, SubscriptionView subscription) {
        BankAccountView bank = BankAccountView.from(r.getDefaultBankAccount());
        return new RestaurantView(r.getId(), r.getId(), r.getName(), r.getSlug(), r.getLogoLink(), r.getStatus(),
                r.getSettings(), bank, bank != null && bank.cassoConfigured(), OwnerRef.from(owner), branchCount,
                branchCount, subscription, subscription == null ? null : subscription.subscriptionId(),
                subscription == null ? null : subscription.startDate(),
                subscription == null ? null : subscription.endDate(), null, r.getCreatedAt(), r.getUpdatedAt());
    }

    public RestaurantView withPaymentHistory(List<PlanPaymentView> history) {
        return new RestaurantView(_id, id, name, slug, logoLink, status, settings, defaultBankAccount, cassoConfigured,
                owner, branchCount, numberOfBranches, subscription, subscriptionId, subscriptionPurchasedDate,
                subscriptionExpireTime, history, createdAt, updatedAt);
    }
}
