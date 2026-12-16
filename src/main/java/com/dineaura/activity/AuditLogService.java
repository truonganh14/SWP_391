package com.dineaura.activity;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
class AuditLogService {
    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 50;
    private static final int MAX_SEARCH_LENGTH = 100;
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pattern SENSITIVE_FIELD = Pattern.compile(
            "(?i).*(password|passwd|secret|token|authorization|cookie|api.?key|private.?key|casso|credential|hash|bank.?pin|account.?number|refresh|jwt).*"
    );
    private static final List<String> CATEGORIES = List.of(
            "menu", "branch_menu", "branch", "payment", "auth", "order", "settings", "table", "room", "subscription", "account");
    private static final List<String> ROLES = List.of("OWNER", "MANAGER", "STAFF", "KDS");

    private final TenantService tenants;
    private final MongoTemplate mongo;
    private final RestaurantRepository restaurants;

    record Pagination(int page, int limit, long total, int totalPages) {}
    record PageData(List<AuditLog> items, Pagination pagination, long totalUnfiltered,
                    List<String> supportedCategories, List<String> supportedRoles, boolean detailSupported) {}

    PageData list(String branchId, String search, String category, String role, LocalDate from, LocalDate to,
                  Integer requestedPage, Integer requestedLimit) {
        Branch branch = tenants.requireBranch(branchId);
        validateFilters(search, from, to);
        int page = requestedPage == null || requestedPage < 1 ? 1 : requestedPage;
        int limit = requestedLimit == null || requestedLimit < 1 ? DEFAULT_LIMIT : Math.min(requestedLimit, MAX_LIMIT);

        List<Criteria> scope = branchScope(branch);
        long totalUnfiltered = mongo.count(query(new Criteria().andOperator(scope)), AuditLog.class);

        List<Criteria> filtered = new ArrayList<>(scope);
        if (search != null && !search.isBlank()) {
            Pattern pattern = Pattern.compile(Pattern.quote(search.trim()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            filtered.add(new Criteria().orOperator(
                    Criteria.where("actorName").regex(pattern),
                    Criteria.where("actorEmail").regex(pattern),
                    Criteria.where("action").regex(pattern),
                    Criteria.where("description").regex(pattern),
                    Criteria.where("targetLabel").regex(pattern),
                    Criteria.where("targetType").regex(pattern)));
        }
        if (category != null && !category.isBlank()) filtered.add(Criteria.where("category").is(category.trim().toLowerCase()));
        if (role != null && !role.isBlank()) filtered.add(Criteria.where("actorRole").is(role.trim().toUpperCase()));

        ZoneId zone = timezone(branch);
        if (from != null) filtered.add(Criteria.where("createdAt").gte(from.atStartOfDay(zone).toInstant()));
        if (to != null) filtered.add(Criteria.where("createdAt").lt(to.plusDays(1).atStartOfDay(zone).toInstant()));

        Query filteredQuery = query(new Criteria().andOperator(filtered));
        long total = mongo.count(filteredQuery, AuditLog.class);
        int totalPages = Math.max(1, (int) Math.ceil((double) total / limit));
        int effectivePage = Math.min(page, totalPages);
        Query pageQuery = query(new Criteria().andOperator(filtered))
                .with(Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "_id")))
                .skip((long) (effectivePage - 1) * limit).limit(limit);
        List<AuditLog> items = mongo.find(pageQuery, AuditLog.class).stream().map(AuditLogService::sanitize).toList();
        return new PageData(items,
                new Pagination(effectivePage, limit, total, totalPages), totalUnfiltered,
                CATEGORIES, ROLES, true);
    }

    AuditLog detail(String branchId, String logId) {
        Branch branch = tenants.requireBranch(branchId);
        List<Criteria> scope = branchScope(branch);
        scope.add(Criteria.where("_id").is(logId));
        AuditLog log = mongo.findOne(query(new Criteria().andOperator(scope)), AuditLog.class);
        if (log == null) throw ApiException.notFound("AUDIT_LOG_NOT_FOUND", "Không tìm thấy nhật ký hoạt động trong chi nhánh này.");
        return sanitize(log);
    }

    private List<Criteria> branchScope(Branch branch) {
        return new ArrayList<>(List.of(
                Criteria.where("restaurantId").is(branch.getRestaurantId()),
                Criteria.where("branchId").is(branch.getId())));
    }

    private ZoneId timezone(Branch branch) {
        return restaurants.findById(branch.getRestaurantId()).map(Restaurant::getSettings)
                .map(settings -> settings.getTimezone()).filter(value -> value != null && !value.isBlank())
                .map(value -> {
                    try { return ZoneId.of(value.trim()); }
                    catch (DateTimeException ignored) { return DEFAULT_ZONE; }
                }).orElse(DEFAULT_ZONE);
    }

    private static void validateFilters(String search, LocalDate from, LocalDate to) {
        if (search != null && search.length() > MAX_SEARCH_LENGTH) {
            throw ApiException.badRequest("INVALID_AUDIT_LOG_SEARCH", "Từ khóa tìm kiếm không được vượt quá 100 ký tự.");
        }
        if (from != null && to != null && (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= 366)) {
            throw ApiException.badRequest("INVALID_AUDIT_LOG_RANGE", "Khoảng ngày phải hợp lệ và không vượt quá 366 ngày.");
        }
    }

    private static AuditLog sanitize(AuditLog log) {
        log.setBefore(sanitizeMap(log.getBefore()));
        log.setAfter(sanitizeMap(log.getAfter()));
        if (log.getChanges() != null) {
            log.setChanges(log.getChanges().stream()
                    .filter(change -> !SENSITIVE_FIELD.matcher(String.valueOf(change.get("field"))).matches())
                    .map(AuditLogService::sanitizeMap).toList());
        }
        return log;
    }

    private static Map<String, Object> sanitizeMap(Map<String, Object> value) {
        if (value == null) return null;
        Map<String, Object> safe = new LinkedHashMap<>();
        value.forEach((key, item) -> {
            if (!SENSITIVE_FIELD.matcher(key).matches()) safe.put(key, sanitizeValue(item));
        });
        return safe;
    }

    private static Object sanitizeValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> converted = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                if (key != null && !SENSITIVE_FIELD.matcher(String.valueOf(key)).matches()) {
                    converted.put(String.valueOf(key), sanitizeValue(item));
                }
            });
            return converted;
        }
        if (value instanceof Collection<?> collection) return collection.stream().map(AuditLogService::sanitizeValue).toList();
        return value;
    }
}
