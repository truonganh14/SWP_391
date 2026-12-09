package com.dineaura.service;

import com.dineaura.dto.request.RegisterPlanRequest;
import com.dineaura.dto.response.PlanCatalogView;
import com.dineaura.dto.response.RegistrationView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Plan;
import com.dineaura.security.AuthUser;
import com.dineaura.util.PlanPricing;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Danh muc goi + mua goi theo hop dong cua frontend ({@code /api/subscriptions}), dung lai mo hinh
 * "gui yeu cau dang ky -> Super Admin duyet" cua WF1: mua goi = tao yeu cau dang ky (cho duyet) theo so thang da chon.
 * Neu cau hinh tai khoan ngan hang cua he thong ({@code PLATFORM_BANK_*}) thi tra kem thong tin chuyen khoan
 * (frontend dung de tao ma VietQR); Admin doi chieu noi dung chuyen khoan roi duyet.
 */
@Service
@RequiredArgsConstructor
public class PlanCatalogService {
    private final PlanService planService;
    private final PlanRegistrationService registrationService;

    @Value("${app.platform-bank.bank-name:}")
    private String bankName;
    @Value("${app.platform-bank.bank-pin:}")
    private String bankPin;
    @Value("${app.platform-bank.account-number:}")
    private String accountNumber;
    @Value("${app.platform-bank.account-name:}")
    private String accountName;

    /** Goi dang mo ban, gia tang dan ({@code order} = thu tu trong danh sach). */
    public List<PlanCatalogView> list() {
        List<PlanCatalogView> views = new ArrayList<>();
        int order = 1;
        for (Plan plan : planService.listAvailable()) {
            views.add(PlanCatalogView.of(plan, order++));
        }
        return views;
    }

    public PlanCatalogView get(String id) {
        Plan plan = planService.getAvailable(id);
        List<Plan> all = planService.listAvailable();
        int order = 1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getId().equals(plan.getId())) order = i + 1;
        }
        return PlanCatalogView.of(plan, order);
    }

    /** Owner mua {@code months} thang cua goi {@code planId}: tao yeu cau dang ky cho Super Admin duyet. */
    public Map<String, Object> buy(AuthUser me, String planId, int months) {
        if (months < 1 || months > PlanPricing.MAX_MONTHS) {
            throw ApiException.badRequest("INVALID_FIELDS",
                    "numberOfMonths phai tu 1 den " + PlanPricing.MAX_MONTHS + ".");
        }
        RegistrationView registration = registrationService.submit(me,
                new RegisterPlanRequest(planId, "Mua " + months + " thang"), months);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("registrationId", registration.id());
        result.put("status", registration.status());
        result.put("numberOfMonths", months);
        result.put("amount", registration.plan().getPrice());
        result.put("currency", registration.plan().getCurrency());
        result.put("bankingDescription", transferContent(registration.id()));
        result.put("paymentInfo", paymentInfo());
        return result;
    }

    /** Noi dung chuyen khoan de Admin doi chieu: "DINEAURA" + 8 ky tu cuoi cua id yeu cau. */
    static String transferContent(String registrationId) {
        String tail = registrationId.length() > 8 ? registrationId.substring(registrationId.length() - 8)
                : registrationId;
        return "DINEAURA" + tail.toUpperCase();
    }

    /** null neu chua cau hinh tai khoan ngan hang cua he thong (frontend chi bao "dang ky thanh cong, cho duyet"). */
    private Map<String, Object> paymentInfo() {
        if (accountNumber == null || accountNumber.isBlank()) return null;
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("bankName", bankName);
        info.put("bankPin", bankPin);
        info.put("bankAccountNumber", accountNumber);
        info.put("accountNumber", accountNumber);
        info.put("bankAccountName", accountName);
        info.put("accountName", accountName);
        return info;
    }
}
