package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.GuestSession;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.table.Table;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import static com.dineaura.payment.PaymentRevenueService.Totals;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
class PaymentAnalyticsService {
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Totals ZERO = new Totals(0, 0, 0, 0);
    private static final long MAX_RANGE_DAYS = 366;

    private final TenantService tenants;
    private final MongoTemplate mongo;
    private final RestaurantRepository restaurants;

    record BranchBreakdown(String branchId, String name, Totals totals) {}
    record Cell(int dayIndex, int hour, long revenue, long orders) {}
    record DurationBucket(String label, long sessions) {}
    record Operations(long servedSessions, double tableTurnover, double averageDurationMinutes,
                      List<DurationBucket> durationBuckets) {}
    record AnalyticsReport(LocalDate from, LocalDate to, String timezone,
                           Totals today, Totals yesterday,
                           Totals totals, Totals previousTotals,
                           Map<LocalDate, Totals> daily,
                           List<BranchBreakdown> branches,
                           List<Cell> cells,
                           Operations operations) {}
    record CellPayment(String id, Instant paidAt, String tableName, String branchName,
                       String paymentMethod, long amount, String cashierName, String transferReference) {}

    AnalyticsReport report(AuthUser user, String branchId, LocalDate from, LocalDate to) {
        Scope scope = resolveScope(user, branchId);
        validateRange(from, to);

        ZoneId zone = timezone(scope.restaurantId());
        long dayCount = ChronoUnit.DAYS.between(from, to) + 1;
        LocalDate previousTo = from.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(dayCount - 1);
        LocalDate today = LocalDate.now(zone);
        LocalDate yesterday = today.minusDays(1);

        boolean todayInMain = !today.isBefore(previousFrom) && !today.isAfter(to);
        boolean yesterdayInMain = !yesterday.isBefore(previousFrom) && !yesterday.isAfter(to);

        Map<String, String> branchNames = loadBranchNames(scope);
        Map<String, Totals> branchTotals = new LinkedHashMap<>();
        branchNames.keySet().forEach(id -> branchTotals.put(id, ZERO));

        Totals totals = ZERO;
        Totals previousTotals = ZERO;
        Totals todayTotals = ZERO;
        Totals yesterdayTotals = ZERO;
        Map<LocalDate, Totals> daily = new TreeMap<>();
        Map<Integer, Totals> hourly = new TreeMap<>();

        var mainQuery = query(paidBetween(scope, previousFrom, to, zone));
        mainQuery.fields().include("paidAt", "amount", "method", "branchId");
        try (var stream = mongo.stream(mainQuery, Payment.class)) {
            for (var it = stream.iterator(); it.hasNext();) {
                Payment payment = it.next();
                if (payment.getPaidAt() == null) continue;
                var paidAt = payment.getPaidAt().atZone(zone);
                var date = paidAt.toLocalDate();
                long amount = amount(payment);
                String method = payment.getMethod();

                if (!date.isBefore(from) && !date.isAfter(to)) {
                    totals = totals.include(amount, method);
                    daily.compute(date, (k, v) -> (v == null ? ZERO : v).include(amount, method));
                    String bId = Objects.requireNonNullElse(payment.getBranchId(), "unknown");
                    branchTotals.compute(bId, (k, v) -> (v == null ? ZERO : v).include(amount, method));
                    int slot = (paidAt.getDayOfWeek().getValue() - 1) * 24 + paidAt.getHour();
                    hourly.compute(slot, (k, v) -> (v == null ? ZERO : v).include(amount, method));
                } else if (!date.isBefore(previousFrom) && !date.isAfter(previousTo)) {
                    previousTotals = previousTotals.include(amount, method);
                }

                if (todayInMain && date.equals(today)) {
                    todayTotals = todayTotals.include(amount, method);
                }
                if (yesterdayInMain && date.equals(yesterday)) {
                    yesterdayTotals = yesterdayTotals.include(amount, method);
                }
            }
        }

        if (!todayInMain || !yesterdayInMain) {
            LocalDate kpiFrom = !yesterdayInMain ? yesterday : today;
            LocalDate kpiTo = !todayInMain ? today : yesterday;
            var kpiQuery = query(paidBetween(scope, kpiFrom, kpiTo, zone));
            kpiQuery.fields().include("paidAt", "amount", "method");
            try (var stream = mongo.stream(kpiQuery, Payment.class)) {
                for (var it = stream.iterator(); it.hasNext();) {
                    Payment payment = it.next();
                    if (payment.getPaidAt() == null) continue;
                    var date = payment.getPaidAt().atZone(zone).toLocalDate();
                    long amount = amount(payment);
                    String method = payment.getMethod();
                    if (!todayInMain && date.equals(today)) {
                        todayTotals = todayTotals.include(amount, method);
                    }
                    if (!yesterdayInMain && date.equals(yesterday)) {
                        yesterdayTotals = yesterdayTotals.include(amount, method);
                    }
                }
            }
        }

        var branches = branchTotals.entrySet().stream()
                .map(entry -> new BranchBreakdown(
                        entry.getKey(),
                        branchNames.getOrDefault(entry.getKey(), entry.getKey()),
                        entry.getValue()))
                .toList();

        var cells = hourly.entrySet().stream()
                .map(entry -> new Cell(entry.getKey() / 24, entry.getKey() % 24,
                        entry.getValue().revenue(), entry.getValue().payments()))
                .toList();

        var operations = operations(scope, from, to, zone, dayCount);

        return new AnalyticsReport(
                from, to, zone.getId(),
                todayTotals, yesterdayTotals,
                totals, previousTotals,
                daily, branches, cells, operations);
    }

    List<CellPayment> cellPayments(AuthUser user, String branchId, LocalDate from, LocalDate to,
                                   int dayIndex, int hour) {
        Scope scope = resolveScope(user, branchId);
        validateRange(from, to);
        if (dayIndex < 0 || dayIndex > 6 || hour < 0 || hour > 23) {
            throw ApiException.badRequest("INVALID_REPORT_CELL", "Khung giờ báo cáo không hợp lệ.");
        }

        ZoneId zone = timezone(scope.restaurantId());
        var paymentsQuery = query(paidBetween(scope, from, to, zone));
        paymentsQuery.fields().include(
                "paidAt", "amount", "method", "invoice", "sessionId",
                "branchId", "staffId", "onlineBankingDescription", "confirmation");

        List<Payment> matched = new ArrayList<>();
        try (var stream = mongo.stream(paymentsQuery, Payment.class)) {
            stream.filter(payment -> {
                if (payment.getPaidAt() == null) return false;
                var at = payment.getPaidAt().atZone(zone);
                return at.getDayOfWeek().getValue() == dayIndex + 1 && at.getHour() == hour;
            }).forEach(matched::add);
        }

        if (matched.isEmpty()) return List.of();

        Map<String, String> branchNames = loadBranchNames(scope);
        Map<String, String> legacyTables = legacyTableNames(scope, matched);
        Map<String, String> staffNames = loadStaffNames(scope.restaurantId(), matched);

        return matched.stream()
                .sorted(Comparator.comparing(Payment::getPaidAt).reversed()
                        .thenComparing(p -> Objects.requireNonNullElse(p.getId(), "")))
                .map(payment -> {
                    String tableName = hasTableName(payment)
                            ? payment.getInvoice().tableName()
                            : payment.getSessionId() == null ? null : legacyTables.get(payment.getSessionId());
                    String bName = payment.getBranchId() == null
                            ? ""
                            : branchNames.getOrDefault(payment.getBranchId(), payment.getBranchId());
                    String cashier = payment.getStaffId() == null ? null : staffNames.get(payment.getStaffId());
                    String method = normalizeMethod(payment.getMethod());
                    String transferRef = resolveTransferReference(payment, method);
                    return new CellPayment(
                            payment.getId(),
                            payment.getPaidAt(),
                            tableName != null ? tableName : "—",
                            bName,
                            method,
                            amount(payment),
                            cashier,
                            transferRef);
                })
                .toList();
    }

    private Scope resolveScope(AuthUser user, String branchId) {
        if (user == null || !user.is(Role.OWNER, Role.MANAGER)) {
            throw ApiException.forbidden("Bạn không có quyền xem báo cáo thống kê này.");
        }
        String restaurantId = tenants.getCurrentRestaurantId();
        String requested = branchId != null && !branchId.isBlank() ? branchId.trim() : null;
        if (user.is(Role.MANAGER) && requested == null) {
            requested = tenants.getAccessibleBranchIds().stream().sorted().findFirst()
                    .orElseThrow(() -> ApiException.forbidden("Tài khoản chưa được gán chi nhánh."));
        }
        String scopedBranchId = requested != null ? tenants.requireBranch(requested).getId() : null;
        return new Scope(restaurantId, scopedBranchId);
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)
                || ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
            throw ApiException.badRequest("INVALID_REPORT_RANGE", "Chọn khoảng ngày hợp lệ, tối đa 366 ngày.");
        }
    }

    private Map<String, String> loadBranchNames(Scope scope) {
        Criteria criteria = where("restaurantId").is(scope.restaurantId()).and("isDeleted").ne(true);
        if (scope.branchId() != null) criteria.and("id").is(scope.branchId());
        var q = query(criteria);
        q.fields().include("name");
        Map<String, String> names = new LinkedHashMap<>();
        for (Branch branch : mongo.find(q, Branch.class)) {
            names.put(branch.getId(), Objects.requireNonNullElse(branch.getName(), branch.getId()));
        }
        return names;
    }

    private Map<String, String> legacyTableNames(Scope scope, List<Payment> payments) {
        var sessionIds = payments.stream()
                .filter(payment -> !hasTableName(payment))
                .map(Payment::getSessionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (sessionIds.isEmpty()) return Map.of();

        var sessionsQuery = query(inScope(scope).and("id").in(sessionIds));
        sessionsQuery.fields().include("tableId");
        var sessions = mongo.find(sessionsQuery, GuestSession.class);
        var tableIds = sessions.stream()
                .map(GuestSession::getTableId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (tableIds.isEmpty()) return Map.of();

        var tableQuery = query(inScope(scope).and("id").in(tableIds));
        tableQuery.fields().include("name");
        Map<String, String> names = new HashMap<>();
        mongo.find(tableQuery, Table.class).forEach(table -> names.put(table.getId(), table.getName()));
        Map<String, String> result = new HashMap<>();
        sessions.forEach(session -> result.put(session.getId(), names.get(session.getTableId())));
        return result;
    }

    private Map<String, String> loadStaffNames(String restaurantId, List<Payment> payments) {
        var staffIds = payments.stream()
                .map(Payment::getStaffId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (staffIds.isEmpty()) return Map.of();

        var staffQuery = query(where("restaurantId").is(restaurantId).and("id").in(staffIds));
        staffQuery.fields().include("name", "email");
        Map<String, String> names = new HashMap<>();
        for (User staff : mongo.find(staffQuery, User.class)) {
            String display = staff.getName() != null && !staff.getName().isBlank()
                    ? staff.getName()
                    : staff.getEmail();
            names.put(staff.getId(), display);
        }
        return names;
    }

    private Operations operations(Scope scope, LocalDate from, LocalDate to, ZoneId zone, long dayCount) {
        var sessionsQuery = query(inScope(scope).and("createdAt")
                .gte(from.atStartOfDay(zone).toInstant())
                .lt(to.plusDays(1).atStartOfDay(zone).toInstant()));
        sessionsQuery.fields().include("createdAt", "endedAt");

        long served = 0;
        long timed = 0;
        long totalSeconds = 0;
        long under30 = 0;
        long between30And60 = 0;
        long between60And90 = 0;
        long over90 = 0;

        try (var stream = mongo.stream(sessionsQuery, GuestSession.class)) {
            for (var it = stream.iterator(); it.hasNext();) {
                GuestSession session = it.next();
                served++;
                if (session.getCreatedAt() != null && session.getEndedAt() != null
                        && !session.getEndedAt().isBefore(session.getCreatedAt())) {
                    long sec = Duration.between(session.getCreatedAt(), session.getEndedAt()).getSeconds();
                    timed++;
                    totalSeconds += sec;
                    double minutes = sec / 60.0;
                    if (minutes < 30) under30++;
                    else if (minutes < 60) between30And60++;
                    else if (minutes < 90) between60And90++;
                    else over90++;
                }
            }
        }

        long activeTables = mongo.count(
                query(inScope(scope).and("isActive").is(true).and("isDeleted").ne(true)),
                Table.class);
        double turnover = activeTables == 0 ? 0.0 : (double) served / activeTables / dayCount;
        double avgMinutes = timed == 0 ? 0.0 : totalSeconds / 60.0 / timed;

        List<DurationBucket> buckets = timed == 0 ? List.of() : List.of(
                new DurationBucket("< 30 phút", under30),
                new DurationBucket("30 – 60 phút", between30And60),
                new DurationBucket("60 – 90 phút", between60And90),
                new DurationBucket("> 90 phút", over90));

        return new Operations(served, turnover, avgMinutes, buckets);
    }

    private ZoneId timezone(String restaurantId) {
        var settings = restaurants.findById(restaurantId).map(Restaurant::getSettings).orElse(null);
        if (settings == null || settings.getTimezone() == null) return DEFAULT_ZONE;
        try {
            return ZoneId.of(settings.getTimezone().trim());
        } catch (DateTimeException ignored) {
            return DEFAULT_ZONE;
        }
    }

    private record Scope(String restaurantId, String branchId) {}

    private static Criteria inScope(Scope scope) {
        Criteria criteria = where("restaurantId").is(scope.restaurantId());
        if (scope.branchId() != null) criteria.and("branchId").is(scope.branchId());
        return criteria;
    }

    private static Criteria paidBetween(Scope scope, LocalDate from, LocalDate to, ZoneId zone) {
        return inScope(scope)
                .and("paymentSuccess").is(true)
                .and("paymentType").ne(Payment.TYPE_SUBSCRIPTION)
                .and("paidAt").gte(from.atStartOfDay(zone).toInstant())
                .lt(to.plusDays(1).atStartOfDay(zone).toInstant());
    }

    private static long amount(Payment payment) {
        return payment.getAmount() == null ? 0 : Math.round(payment.getAmount());
    }

    private static boolean hasTableName(Payment payment) {
        return payment.getInvoice() != null && payment.getInvoice().tableName() != null
                && !payment.getInvoice().tableName().isBlank();
    }

    private static String normalizeMethod(String method) {
        if (Payment.METHOD_CASH.equalsIgnoreCase(method)) return "CASH";
        if (Payment.METHOD_ONLINE.equalsIgnoreCase(method)) return "TRANSFER";
        return method == null ? "UNKNOWN" : method.toUpperCase();
    }

    private static String resolveTransferReference(Payment payment, String normalizedMethod) {
        if (!"TRANSFER".equals(normalizedMethod)) return null;
        if (payment.getOnlineBankingDescription() != null && !payment.getOnlineBankingDescription().isBlank()) {
            return payment.getOnlineBankingDescription();
        }
        if (payment.getConfirmation() != null && !payment.getConfirmation().isBlank()) {
            return payment.getConfirmation();
        }
        return null;
    }
}
