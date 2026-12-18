package com.dineaura.admin;

import com.dineaura.common.ApiException;
import com.dineaura.common.PageResult;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.SubscriptionBilling.Paid;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * WF1 - Admin: lich su thanh toan goi dich vu cua toan he thong (chi doc).
 * Nguon: restaurants.subscriptionPayments (ban ghi chi duoc them khi Casso xac nhan da nhan tien).
 */
@Service
@RequiredArgsConstructor
public class AdminTransactionService {
    private final MongoTemplate mongo;

    record Tx(Restaurant restaurant, User owner, Paid paid) {
    }

    public PageResult<Map<String, Object>> list(String q, String plan, String restaurantId, String from, String to,
                                                Integer page, Integer limit) {
        int p = PageResult.safePage(page);
        int l = Math.min(PageResult.safeLimit(limit), 100);
        List<Tx> all = load(q, plan, restaurantId, from, to);
        List<Map<String, Object>> items = all.stream().skip((long) (p - 1) * l).limit(l).map(this::view).toList();
        return new PageResult<>(items, all.size(), p, l);
    }

    public Map<String, Object> summary(String q, String plan, String restaurantId, String from, String to) {
        List<Tx> all = load(q, plan, restaurantId, from, to);
        long amount = all.stream().mapToLong(t -> t.paid().amount()).sum();
        Map<String, List<Tx>> byPlan = all.stream().collect(Collectors.groupingBy(
                t -> t.paid().planName() == null ? "" : t.paid().planName(), LinkedHashMap::new, Collectors.toList()));
        List<Map<String, Object>> plans = byPlan.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", e.getKey());
            m.put("payments", (long) e.getValue().size());
            m.put("amount", e.getValue().stream().mapToLong(t -> t.paid().amount()).sum());
            return m;
        }).sorted(Comparator.comparingLong((Map<String, Object> m) -> (Long) m.get("amount")).reversed()).toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("amount", amount);
        out.put("payments", (long) all.size());
        out.put("average", all.isEmpty() ? 0L : Math.round((double) amount / all.size()));
        out.put("byPlan", plans);
        out.put("topPlan", plans.isEmpty() ? null : plans.get(0));
        return out;
    }

    /** CSV (UTF-8 co BOM de Excel doc dung tieng Viet). Chong CSV injection bang cach chen dau ' truoc = + - @. */
    public String exportCsv(String q, String plan, String restaurantId, String from, String to) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Mã giao dịch,Nhà hàng,Chủ nhà hàng,Email chủ nhà hàng,Gói,Số tháng,Số tiền (VND),Thanh toán lúc,Hết hạn mới\r\n");
        for (Tx t : load(q, plan, restaurantId, from, to)) {
            Paid pd = t.paid();
            sb.append(csv(pd.code())).append(',').append(csv(t.restaurant().getName())).append(',')
                    .append(csv(t.owner() == null ? "" : t.owner().getName())).append(',')
                    .append(csv(t.owner() == null ? "" : t.owner().getEmail())).append(',')
                    .append(csv(pd.planName())).append(',').append(pd.months()).append(',').append(pd.amount()).append(',')
                    .append(pd.paidAt()).append(',').append(pd.expiresAt() == null ? "" : pd.expiresAt()).append("\r\n");
        }
        return sb.toString();
    }

    List<Tx> load(String q, String plan, String restaurantId, String from, String to) {
        Instant start = from == null || from.isBlank() ? null : day(from).atStartOfDay(AdminDashboardService.BUSINESS_ZONE).toInstant();
        Instant end = to == null || to.isBlank() ? null
                : day(to).plusDays(1).atStartOfDay(AdminDashboardService.BUSINESS_ZONE).toInstant();
        if (start != null && end != null && !start.isBefore(end)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.");
        }
        Criteria inner = new Criteria();
        if (start != null && end != null) inner = where("paidAt").gte(start).lt(end);
        else if (start != null) inner = where("paidAt").gte(start);
        else if (end != null) inner = where("paidAt").lt(end);
        Criteria c = start == null && end == null ? where("subscriptionPayments.0").exists(true)
                : where("subscriptionPayments").elemMatch(inner);
        if (restaurantId != null && !restaurantId.isBlank()) {
            if (!ObjectId.isValid(restaurantId)) return List.of();
            c = new Criteria().andOperator(c, where("id").is(restaurantId));
        }
        List<Restaurant> restaurants = mongo.find(query(c), Restaurant.class);
        Map<String, User> owners = mongo.find(query(where("id").in(restaurants.stream().map(Restaurant::getOwnerId)
                .filter(id -> id != null && ObjectId.isValid(id)).distinct().toList())), User.class)
                .stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return restaurants.stream()
                .flatMap(r -> r.getSubscriptionPayments() == null ? java.util.stream.Stream.<Tx>empty()
                        : r.getSubscriptionPayments().stream().map(pd -> new Tx(r, owners.get(r.getOwnerId()), pd)))
                .filter(t -> t.paid().paidAt() != null)
                .filter(t -> start == null || !t.paid().paidAt().isBefore(start))
                .filter(t -> end == null || t.paid().paidAt().isBefore(end))
                .filter(t -> plan == null || plan.isBlank() || plan.equalsIgnoreCase(t.paid().planName()))
                .filter(t -> needle.isEmpty() || haystack(t).contains(needle))
                .sorted(Comparator.comparing((Tx t) -> t.paid().paidAt()).reversed()
                        .thenComparing(t -> String.valueOf(t.paid().code())))
                .toList();
    }

    private Map<String, Object> view(Tx t) {
        Paid pd = t.paid();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", pd.code());
        m.put("restaurantId", t.restaurant().getId());
        m.put("restaurantName", t.restaurant().getName());
        m.put("ownerName", t.owner() == null ? null : t.owner().getName());
        m.put("ownerEmail", t.owner() == null ? null : t.owner().getEmail());
        m.put("planName", pd.planName());
        m.put("months", pd.months());
        m.put("amount", pd.amount());
        m.put("paidAt", pd.paidAt());
        m.put("expiresAt", pd.expiresAt());
        m.put("gatewayId", pd.gatewayId());
        return m;
    }

    private static String haystack(Tx t) {
        return String.join(" ", String.valueOf(t.paid().code()), String.valueOf(t.restaurant().getName()),
                t.owner() == null ? "" : String.valueOf(t.owner().getName()),
                t.owner() == null ? "" : String.valueOf(t.owner().getEmail())).toLowerCase(Locale.ROOT);
    }

    private static LocalDate day(String value) {
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("INVALID_DATE", "Ngày phải có dạng yyyy-MM-dd.");
        }
    }

    private static String csv(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
