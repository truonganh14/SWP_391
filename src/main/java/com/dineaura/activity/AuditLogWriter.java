package com.dineaura.activity;

import com.dineaura.branch.Branch;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.security.AuthUser;
import com.dineaura.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AuditLogWriter {
    private final MongoTemplate mongo;

    public void record(TenantContext tenant, Branch branch, String category, String action,
                       String description, String targetType, String targetId, String targetLabel,
                       Map<String, Object> before, Map<String, Object> after) {
        if (mongo == null) return;
        List<Map<String, Object>> changes = after.entrySet().stream()
                .filter(entry -> !Objects.deepEquals(before.get(entry.getKey()), entry.getValue()))
                .map(entry -> {
                    Map<String, Object> change = new LinkedHashMap<>();
                    change.put("field", entry.getKey());
                    change.put("before", before.get(entry.getKey()));
                    change.put("after", entry.getValue());
                    return change;
                }).toList();
        if (changes.isEmpty()) return;

        AuthUser actor = CurrentUser.require();
        AuditLog log = new AuditLog();
        log.setRestaurantId(tenant.restaurantId());
        log.setBranchId(branch.getId());
        log.setActorId(actor.id());
        log.setActorName(actor.name());
        log.setActorEmail(actor.email());
        log.setActorRole(actor.role().name());
        log.setCategory(category);
        log.setAction(action);
        log.setIpAddress(requestIpAddress());
        log.setDescription(description);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setTargetLabel(targetLabel);
        log.setChanges(changes);
        log.setBefore(new LinkedHashMap<>(before));
        log.setAfter(new LinkedHashMap<>(after));
        log.setDemo(false);
        mongo.insert(log);
    }

    public void branchHoursUpdated(TenantContext tenant, Branch branch,
                                   List<Map<String, Object>> before, List<Map<String, Object>> after,
                                   List<Map<String, Object>> changes) {
        if (mongo == null) return;
        AuthUser actor = CurrentUser.require();
        AuditLog log = new AuditLog();
        log.setRestaurantId(tenant.restaurantId());
        log.setBranchId(branch.getId());
        log.setActorId(actor.id());
        log.setActorName(actor.name());
        log.setActorEmail(actor.email());
        log.setActorRole(actor.role().name());
        log.setCategory("settings");
        log.setAction("BRANCH_HOURS_UPDATED");
        log.setIpAddress(requestIpAddress());
        log.setDescription("Cập nhật khung giờ phục vụ của chi nhánh.");
        log.setTargetType("branch");
        log.setTargetId(branch.getId());
        log.setTargetLabel(branch.getName());
        log.setChanges(changes);
        log.setBefore(Map.of("openningHours", before));
        log.setAfter(Map.of("openningHours", after));
        log.setDemo(false);
        mongo.insert(log);
    }

    private static String requestIpAddress() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            String remoteAddress = request.getRemoteAddr();
            return remoteAddress == null || remoteAddress.isBlank() ? null : remoteAddress;
        }
        return null;
    }
}
