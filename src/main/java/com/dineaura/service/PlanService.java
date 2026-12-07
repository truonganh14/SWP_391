package com.dineaura.service;

import com.dineaura.dto.request.PlanRequest;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Plan;
import com.dineaura.repository.PlanRepository;
import com.dineaura.util.Ids;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PlanService {
    private final PlanRepository planRepository;

    /** Goi dang mo ban, gia tang dan: danh cho Owner chon. */
    public List<Plan> listAvailable() {
        return planRepository.findByIsDeletedFalseAndIsActiveTrue(Sort.by("price", "durationDays"));
    }

    /** Moi goi chua xoa (ke ca dang tat): danh cho Super Admin. */
    public List<Plan> listAll() {
        return planRepository.findByIsDeletedFalse(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    public Plan getById(String id) {
        return planRepository.findByIdAndIsDeletedFalse(Ids.require(id, "planId"))
                .orElseThrow(() -> ApiException.notFound("PLAN_NOT_FOUND", "Khong tim thay goi dich vu."));
    }

    /** Goi Owner duoc phep dang ky: ton tai va dang mo ban. */
    public Plan getAvailable(String id) {
        Plan plan = getById(id);
        if (!plan.getIsActive()) {
            throw ApiException.badRequest("PLAN_NOT_AVAILABLE", "Goi dich vu nay hien khong mo dang ky.");
        }
        return plan;
    }

    public Plan create(PlanRequest req) {
        String name = req.name().trim();
        if (planRepository.existsByNameIgnoreCaseAndIsDeletedFalse(name)) {
            throw ApiException.conflict("PLAN_NAME_EXISTS", "Ten goi da ton tai.");
        }
        Plan plan = new Plan();
        apply(plan, req, name);
        return planRepository.save(plan);
    }

    public Plan update(String id, PlanRequest req) {
        Plan plan = getById(id);
        String name = req.name().trim();
        if (planRepository.existsByNameIgnoreCaseAndIsDeletedFalseAndIdNot(name, plan.getId())) {
            throw ApiException.conflict("PLAN_NAME_EXISTS", "Ten goi da ton tai.");
        }
        apply(plan, req, name);
        return planRepository.save(plan);
    }

    public Plan setActive(String id, boolean active) {
        Plan plan = getById(id);
        plan.setIsActive(active);
        return planRepository.save(plan);
    }

    /** Xoa mem. Dang ky / subscription da co giu ban chup goi nen khong bi anh huong. */
    public void delete(String id) {
        Plan plan = getById(id);
        plan.setIsDeleted(true);
        plan.setIsActive(false);
        planRepository.save(plan);
    }

    private void apply(Plan plan, PlanRequest req, String name) {
        plan.setName(name);
        plan.setDescription(req.description() == null ? null : req.description().trim());
        plan.setPrice(req.price());
        if (req.currency() != null && !req.currency().isBlank()) {
            plan.setCurrency(req.currency().trim().toUpperCase());
        }
        plan.setDurationDays(req.durationDays());
        List<String> features = new ArrayList<>();
        if (req.features() != null) {
            req.features().forEach(f -> features.add(f.trim()));
        }
        plan.setFeatures(features);
        Set<String> permissions = new LinkedHashSet<>();
        if (req.permissions() != null) {
            req.permissions().forEach(p -> permissions.add(p.trim().toUpperCase(Locale.ROOT)));
        }
        plan.setPermissions(permissions);
        plan.setMaxBranches(req.maxBranches());
        plan.setMaxTables(req.maxTables());
        plan.setMaxStaff(req.maxStaff());
        if (req.isActive() != null) {
            plan.setIsActive(req.isActive());
        }
    }
}
