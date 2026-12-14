package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.customer.GuestSession;
import com.dineaura.menu.dto.TopMenuItemResponse;
import com.dineaura.menu.service.MenuAnalyticsService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.table.Table;
import com.dineaura.table.TableStatusService;
import com.dineaura.table.TableStatusSnapshotResponse.TableStatusItem;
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
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.dineaura.payment.PaymentRevenueService.Totals;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
class BranchAnalyticsService {
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Totals ZERO = new Totals(0, 0, 0, 0);

    private final TenantService tenants;
    private final MongoTemplate mongo;
    private final MenuAnalyticsService menu;
    private final TableStatusService tables;
    private final RestaurantRepository restaurants;

    record Cell(int dayIndex, int hour, long revenue, long orders) {}
    record CellPayment(String id, Instant paidAt, String tableName, String paymentMethod, long amount) {}
    record LiveTables(int totalTables, int occupiedTables, long activeSessionsCount) {}
    record Operations(long servedSessions, double tableTurnover, double averageDurationMinutes) {}
    record Report(LocalDate from, LocalDate to, String timezone, Totals today, Totals yesterday, Totals totals,
                  Map<LocalDate, Totals> daily, List<TopMenuItemResponse> topItems, List<Cell> cells,
                  LiveTables liveTables, Operations operations) {}

    Report report(String branchId, String period) {
        Branch branch = tenants.requireBranch(branchId);
        ZoneId zone = timezone(branch);
        LocalDate today = LocalDate.now(zone);
        LocalDate yesterday = today.minusDays(1);
        LocalDate from = switch (period) {
            case "7d" -> today.minusDays(6);
            case "30d" -> today.minusDays(29);
            case "this_month" -> today.withDayOfMonth(1);
            default -> throw ApiException.badRequest("INVALID_REPORT_PERIOD", "Kỳ báo cáo không hợp lệ.");
        };
        LocalDate queryFrom = from.isBefore(yesterday) ? from : yesterday;
        var paymentQuery = query(paidBetween(branch, queryFrom, today, zone));
        paymentQuery.fields().include("paidAt", "amount", "method");

        Totals totals = ZERO;
        Map<LocalDate, Totals> daily = new TreeMap<>();
        Map<Integer, Totals> hourly = new TreeMap<>();
        try (var stream = mongo.stream(paymentQuery, Payment.class)) {
            for (var iterator = stream.iterator(); iterator.hasNext();) {
                Payment payment = iterator.next();
                var paidAt = payment.getPaidAt().atZone(zone);
                var date = paidAt.toLocalDate();
                long amount = amount(payment);
                String method = payment.getMethod();
                daily.compute(date, (key, value) -> (value == null ? ZERO : value).include(amount, method));
                if (date.isBefore(from)) continue;

                totals = totals.include(amount, method);
                int slot = (paidAt.getDayOfWeek().getValue() - 1) * 24 + paidAt.getHour();
                hourly.compute(slot, (key, value) -> (value == null ? ZERO : value).include(amount, method));
            }
        }

        Totals todayTotals = daily.getOrDefault(today, ZERO);
        Totals yesterdayTotals = daily.getOrDefault(yesterday, ZERO);
        if (yesterday.isBefore(from)) daily.remove(yesterday);
        var cells = hourly.entrySet().stream().map(entry -> new Cell(entry.getKey() / 24, entry.getKey() % 24,
                entry.getValue().revenue(), entry.getValue().payments())).toList();
        var topItems = menu.topSellingByBranch(branch.getId(), from.toString(), today.toString(), null, 10).items();
        var snapshot = tables.snapshot(branch);
        int activeTables = (int) snapshot.tables().stream().filter(TableStatusItem::isActive).count();
        var live = new LiveTables(activeTables, snapshot.summary().occupied(),
                snapshot.tables().stream().filter(TableStatusItem::guestSessionOpen).count());
        return new Report(from, today, zone.getId(), todayTotals, yesterdayTotals, totals, daily, topItems, cells,
                live, operations(branch, from, today, zone, live.totalTables()));
    }

    List<CellPayment> cellPayments(String branchId, LocalDate from, LocalDate to, int dayIndex, int hour) {
        Branch branch = tenants.requireBranch(branchId);
        if (dayIndex < 0 || dayIndex > 6 || hour < 0 || hour > 23
                || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= 31) {
            throw ApiException.badRequest("INVALID_REPORT_CELL", "Khung giờ hoặc kỳ báo cáo không hợp lệ.");
        }
        ZoneId zone = timezone(branch);
        var paymentsQuery = query(paidBetween(branch, from, to, zone));
        paymentsQuery.fields().include("paidAt", "amount", "method", "invoice", "sessionId");
        List<Payment> payments = new ArrayList<>();
        try (var stream = mongo.stream(paymentsQuery, Payment.class)) {
            stream.filter(payment -> {
                var at = payment.getPaidAt().atZone(zone);
                return at.getDayOfWeek().getValue() == dayIndex + 1 && at.getHour() == hour;
            }).forEach(payments::add);
        }
        Map<String, String> legacyNames = legacyTableNames(branch, payments);
        return payments.stream()
                .sorted(Comparator.comparing(Payment::getPaidAt).reversed().thenComparing(Payment::getId))
                .map(payment -> new CellPayment(payment.getId(), payment.getPaidAt(),
                        hasTableName(payment) ? payment.getInvoice().tableName()
                                : payment.getSessionId() == null ? null : legacyNames.get(payment.getSessionId()),
                        payment.getMethod(), amount(payment)))
                .toList();
    }

    private Map<String, String> legacyTableNames(Branch branch, List<Payment> payments) {
        var sessionIds = payments.stream().filter(payment -> !hasTableName(payment))
                .map(Payment::getSessionId).filter(id -> id != null).distinct().toList();
        if (sessionIds.isEmpty()) return Map.of();
        var sessionsQuery = query(inBranch(branch).and("id").in(sessionIds));
        sessionsQuery.fields().include("tableId");
        var sessions = mongo.find(sessionsQuery, GuestSession.class);
        var tableIds = sessions.stream().map(GuestSession::getTableId).filter(id -> id != null).distinct().toList();
        if (tableIds.isEmpty()) return Map.of();
        var tableQuery = query(inBranch(branch).and("id").in(tableIds));
        tableQuery.fields().include("name");
        Map<String, String> names = new HashMap<>();
        mongo.find(tableQuery, Table.class).forEach(table -> names.put(table.getId(), table.getName()));
        Map<String, String> result = new HashMap<>();
        sessions.forEach(session -> result.put(session.getId(), names.get(session.getTableId())));
        return result;
    }

    private Operations operations(Branch branch, LocalDate from, LocalDate to, ZoneId zone, int totalTables) {
        var sessionsQuery = query(inBranch(branch).and("createdAt")
                .gte(from.atStartOfDay(zone).toInstant()).lt(to.plusDays(1).atStartOfDay(zone).toInstant()));
        sessionsQuery.fields().include("createdAt", "endedAt");
        long served = 0;
        long timed = 0;
        long seconds = 0;
        try (var stream = mongo.stream(sessionsQuery, GuestSession.class)) {
            for (var iterator = stream.iterator(); iterator.hasNext();) {
                GuestSession session = iterator.next();
                served++;
                if (session.getEndedAt() != null && !session.getEndedAt().isBefore(session.getCreatedAt())) {
                    timed++;
                    seconds += Duration.between(session.getCreatedAt(), session.getEndedAt()).getSeconds();
                }
            }
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return new Operations(served, totalTables == 0 ? 0 : (double) served / totalTables / days,
                timed == 0 ? 0 : seconds / 60.0 / timed);
    }

    private ZoneId timezone(Branch branch) {
        var settings = restaurants.findById(branch.getRestaurantId()).map(Restaurant::getSettings).orElse(null);
        if (settings == null || settings.getTimezone() == null) return DEFAULT_ZONE;
        try {
            return ZoneId.of(settings.getTimezone().trim());
        } catch (DateTimeException ignored) {
            return DEFAULT_ZONE;
        }
    }

    private static Criteria inBranch(Branch branch) {
        return where("restaurantId").is(branch.getRestaurantId()).and("branchId").is(branch.getId());
    }

    private static Criteria paidBetween(Branch branch, LocalDate from, LocalDate to, ZoneId zone) {
        return inBranch(branch).and("paymentSuccess").is(true).and("paymentType").ne(Payment.TYPE_SUBSCRIPTION)
                .and("paidAt").gte(from.atStartOfDay(zone).toInstant()).lt(to.plusDays(1).atStartOfDay(zone).toInstant());
    }

    private static long amount(Payment payment) {
        return payment.getAmount() == null ? 0 : Math.round(payment.getAmount());
    }

    private static boolean hasTableName(Payment payment) {
        return payment.getInvoice() != null && payment.getInvoice().tableName() != null
                && !payment.getInvoice().tableName().isBlank();
    }
}
