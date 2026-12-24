package com.dineaura.restaurant;

import com.dineaura.common.ApiException;
import com.dineaura.common.StarterSubscription;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.plan.PlanService;
import com.dineaura.restaurant.dto.DefaultBankAccountRequest;
import com.dineaura.restaurant.dto.DefaultBankAccountResponse;
import com.dineaura.restaurant.dto.RestaurantProfileRequest;
import com.dineaura.restaurant.dto.RestaurantResponse;
import com.dineaura.security.CurrentUser;
import com.dineaura.security.CassoTokenEncryptionService;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.AggregationUpdate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.text.Normalizer;
import java.time.ZoneId;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
public class RestaurantService {
    private static final Pattern SLUG = Pattern.compile(RestaurantProfileRequest.SLUG);
    /** WF1 - slug trung duong dan he thong cua admin-fe (vd /admin/dashboard) se dung voi /:slug/dashboard. */
    static final java.util.Set<String> RESERVED_SLUGS = java.util.Set.of("admin", "api", "auth", "login", "register",
            "verify-email", "forgot-password", "change-password", "create-restaurant", "dashboard", "settings", "branches");
    private final RestaurantRepository restaurants;
    private final TenantService tenants;
    private final MongoTemplate mongo;
    private final StarterSubscription starter;
    private final PlanService plans;
    private final SubscriptionBilling billing;
    private final BankAccountLookup bankLookup;
    private final CassoTokenEncryptionService casso;

    public RestaurantResponse create(RestaurantProfileRequest request) {
        String ownerId = ownerId();
        if (hasText(CurrentUser.require().restaurantId())) {
            throw alreadyOwned();
        }
        String name = request.name().strip();
        String slug = resolveSlug(request.slug(), name);
        if (slug != null && RESERVED_SLUGS.contains(slug)) {
            throw slugTaken();
        }
        validateDetails(request);
        ensureIndexes();
        rejectExistingRestaurant(ownerId);
        if (restaurants.existsBySlug(slug)) {
            throw slugTaken();
        }

        Restaurant restaurant = new Restaurant();
        restaurant.setOwnerId(ownerId);
        restaurant.setName(name);
        restaurant.setSlug(slug);
        if (request.logoLink() != null) {
            restaurant.setLogoLink(request.logoLink());
        }
        applyInitialDetails(restaurant, request);
        try {
            restaurants.insert(restaurant);
        } catch (DuplicateKeyException failure) {
            rejectExistingRestaurant(ownerId);
            if (restaurants.existsBySlug(slug)) {
                throw slugTaken();
            }
            throw failure;
        }
        linkOwner(ownerId, restaurant.getId());
        return response(restaurant, 0);
    }

    public RestaurantResponse owned() {
        Restaurant restaurant = currentRestaurant(ownerId());
        return response(restaurant, tenants.getAccessibleBranchIds().size());
    }

    public RestaurantResponse activateTrial() {
        Restaurant restaurant = starter.activate(currentRestaurant(ownerId()));
        return response(restaurant, tenants.getAccessibleBranchIds().size());
    }

    public PlanService.OwnerPlans ownedPlans() {
        return plans.forOwner(currentRestaurant(ownerId()).getSubscriptionId());
    }

    public SubscriptionBilling.View subscriptionPayments() {
        return billing.view(currentRestaurant(ownerId()));
    }

    public SubscriptionBilling.Checkout beginSubscriptionPayment(String planId, int months) {
        return billing.begin(currentRestaurant(ownerId()), planId, months);
    }

    // Lấy thông tin tài khoản ngân hàng mặc định đã che số của nhà hàng hiện tại
    public DefaultBankAccountResponse defaultBankAccount() {
        return DefaultBankAccountResponse.from(currentRestaurant(ownerId()).getDefaultBankAccount());
    }

    // Gọi dịch vụ tra cứu tên chủ tài khoản ngân hàng cho chủ nhà hàng
    public String lookupBankAccountName(String bankPin, String accountNumber) {
        currentRestaurant(ownerId());
        return bankLookup.lookup(bankPin, accountNumber);
    }

    // Cập nhật tài khoản ngân hàng mặc định và mã hóa token Casso cho nhà hàng
    public DefaultBankAccountResponse updateDefaultBankAccount(DefaultBankAccountRequest request) {
        String ownerId = ownerId();
        Restaurant current = currentRestaurant(ownerId);
        Document bank = new Document("bankName", request.bankName()).append("accountName", request.accountName())
                .append("accountNumber", request.accountNumber());
        put(bank, "bankPin", request.bankPin());
        if (request.cassoSecretToken() != null) {
            var encrypted = casso.encrypt(request.cassoSecretToken());
            bank.append("cassoSecretToken", encrypted.ciphertext()).append("iv", encrypted.iv())
                    .append("authTag", encrypted.authTag()).append("cassoEncryptionVersion", CassoTokenEncryptionService.FORMAT_VERSION);
        }

        // Merge atomically so optional fields, future metadata, and concurrent profile updates are preserved.
        Document fields = new Document("updatedAt", "$$NOW");
        mergeProfileFields(fields, "defaultBankAccount", bank);
        var filter = query(where("id").is(current.getId()).and("ownerId").is(ownerId));
        var update = AggregationUpdate.from(List.of(context -> new Document("$set", fields)));
        Restaurant updated = mongo.findAndModify(filter, update, FindAndModifyOptions.options().returnNew(true), Restaurant.class);
        if (updated == null) throw notFound();
        return DefaultBankAccountResponse.from(updated.getDefaultBankAccount());
    }

    public RestaurantResponse update(RestaurantProfileRequest request) {
        String ownerId = ownerId();
        Restaurant current = currentRestaurant(ownerId);
        validateDetails(request);
        String name = request.name() == null ? null : request.name().strip();
        String slug = resolveSlug(request.slug(), name);
        if (slug != null && RESERVED_SLUGS.contains(slug)) {
            throw slugTaken();
        }
        ensureIndexes();

        Document fields = new Document("updatedAt", "$$NOW");
        putLiteral(fields, "name", name);
        putLiteral(fields, "slug", slug);
        putLiteral(fields, "logoLink", request.logoLink());
        mergeProfileFields(fields, "settings", settingsFields(request.settings()));
        mergeProfileFields(fields, "defaultBankAccount", bankFields(request.defaultBankAccount()));
        var update = AggregationUpdate.from(List.of(context -> new Document("$set", fields)));
        var filter = query(where("id").is(current.getId()).and("ownerId").is(ownerId));
        int visibleBranchCount = tenants.getAccessibleBranchIds().size();
        try {
            Restaurant result = mongo.findAndModify(filter, update,
                    FindAndModifyOptions.options().returnNew(true), Restaurant.class);
            if (result == null) {
                throw notFound();
            }
            return response(result, visibleBranchCount);
        } catch (DuplicateKeyException failure) {
            if (slug != null && restaurants.existsBySlug(slug)) {
                throw slugTaken();
            }
            throw failure;
        }
    }

    private RestaurantResponse response(Restaurant restaurant, int visibleBranchCount) {
        Integer branchLimit = null;
        String subscriptionId = restaurant.getSubscriptionId();
        if (subscriptionId != null && ObjectId.isValid(subscriptionId)) {
            Document plan = mongo.findById(new ObjectId(subscriptionId), Document.class, StarterSubscription.COLLECTION);
            if (plan != null && plan.get("numberOfBranch") instanceof Number limit) {
                branchLimit = limit.intValue();
            }
        }
        return RestaurantResponse.from(restaurant, visibleBranchCount, branchLimit);
    }

    private String ownerId() {
        if (tenants.getCurrentRole() != Role.OWNER) {
            throw ApiException.forbidden("Only an owner can manage a restaurant.");
        }
        String id = tenants.getCurrentUserId();
        if (id == null || !ObjectId.isValid(id)) {
            throw ApiException.forbidden("Invalid owner identity.");
        }
        return new ObjectId(id).toHexString();
    }

    private Restaurant currentRestaurant(String ownerId) {
        if (!restaurants.existsByOwnerId(ownerId)) {
            throw notFound();
        }
        return tenants.requireRestaurant(tenants.getCurrentRestaurantId());
    }

    private void rejectExistingRestaurant(String ownerId) {
        restaurants.findFirstByOwnerId(ownerId).ifPresent(restaurant -> {
            // A retry can finish linking a restaurant whose insert was already acknowledged.
            linkOwner(ownerId, restaurant.getId());
            throw alreadyOwned();
        });
    }

    private void linkOwner(String ownerId, String restaurantId) {
        // Restaurant.ownerId is authoritative. Set the reverse reference only after the
        // restaurant exists, and never overwrite a concurrent assignment to another tenant.
        Criteria owner = where("id").is(ownerId).and("role").is(Role.OWNER)
                .and("status").regex("^active$", "i");
        var filter = query(owner.and("restaurantId").in(null, "", restaurantId));
        var result = mongo.updateFirst(filter, Update.update("restaurantId", restaurantId)
                .currentDate("updatedAt"), User.class);
        if (result.getMatchedCount() == 0) {
            throw ApiException.conflict("OWNER_ASSOCIATION_CHANGED", "The owner association has changed.");
        }
    }

    private void ensureIndexes() {
        // Provision lazily, as in UserIndexes, so MongoDB downtime cannot block startup.
        var indexes = mongo.indexOps(Restaurant.class);
        indexes.ensureIndex(new Index().on("ownerId", Sort.Direction.ASC).unique().named("restaurant_owner_unique")
                .partial(PartialIndexFilter.of(new Document("ownerId", new Document("$type", "objectId")))));
        indexes.ensureIndex(new Index().on("slug", Sort.Direction.ASC).unique().named("restaurant_slug_unique")
                .partial(PartialIndexFilter.of(new Document("slug", new Document("$type", "string")))));
    }

    static String resolveSlug(String supplied, String name) {
        if (supplied != null || name == null) {
            return supplied;
        }
        String slug = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (!SLUG.matcher(slug).matches()) {
            throw ApiException.badRequest("INVALID_SLUG", "Supply a slug using lowercase letters, digits and hyphens.");
        }
        return slug;
    }

    static void validateDetails(RestaurantProfileRequest request) {
        if (request.logoLink() != null && !isHttpUrl(request.logoLink())) {
            throw ApiException.badRequest("INVALID_LOGO_LINK", "Logo must be an absolute HTTP or HTTPS URL.");
        }
        var settings = request.settings();
        if (settings == null) {
            return;
        }
        if (settings.currency() != null) {
            try {
                Currency.getInstance(settings.currency());
            } catch (IllegalArgumentException ex) {
                throw ApiException.badRequest("INVALID_CURRENCY", "Use an ISO 4217 currency code supported by Java.");
            }
        }
        if (settings.timezone() != null && !ZoneId.getAvailableZoneIds().contains(settings.timezone())) {
            throw ApiException.badRequest("INVALID_TIMEZONE", "Use a timezone from the IANA database.");
        }
    }

    private static boolean isHttpUrl(String value) {
        try {
            URI uri = URI.create(value);
            return uri.getHost() != null && uri.getUserInfo() == null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static void applyInitialDetails(Restaurant restaurant, RestaurantProfileRequest request) {
        var settings = request.settings();
        if (settings != null) {
            var defaults = restaurant.getSettings();
            if (settings.currency() != null) defaults.setCurrency(settings.currency());
            if (settings.timezone() != null) defaults.setTimezone(settings.timezone());
            if (settings.taxRate() != null) defaults.setTaxRate(settings.taxRate().doubleValue());
        }
        var bank = request.defaultBankAccount();
        if (bank != null && !bankFields(bank).isEmpty()) {
            var account = new DefaultBankAccount();
            account.setBankName(bank.bankName());
            account.setAccountName(bank.accountName());
            account.setAccountNumber(bank.accountNumber());
            restaurant.setDefaultBankAccount(account);
        }
    }

    private static Document settingsFields(RestaurantProfileRequest.SettingsRequest settings) {
        Document fields = new Document();
        if (settings != null) {
            put(fields, "currency", settings.currency());
            put(fields, "timezone", settings.timezone());
            put(fields, "taxRate", settings.taxRate() == null ? null : settings.taxRate().doubleValue());
        }
        return fields;
    }

    private static Document bankFields(RestaurantProfileRequest.BankAccountRequest account) {
        Document fields = new Document();
        if (account != null) {
            put(fields, "bankName", account.bankName());
            put(fields, "accountName", account.accountName());
            put(fields, "accountNumber", account.accountNumber());
        }
        return fields;
    }

    private static void mergeProfileFields(Document fields, String path, Document changes) {
        if (!changes.isEmpty()) {
            fields.put(path, new Document("$mergeObjects", List.of("$" + path, new Document("$literal", changes))));
        }
    }

    private static void putLiteral(Document fields, String field, Object value) {
        if (value != null) {
            fields.put(field, new Document("$literal", value));
        }
    }

    private static void put(Document fields, String field, Object value) {
        if (value != null) {
            fields.put(field, value);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static ApiException alreadyOwned() {
        return ApiException.conflict("ALREADY_OWNED_RESTAURANT", "This owner already has a restaurant.");
    }

    private static ApiException slugTaken() {
        return ApiException.conflict("SLUG_ALREADY_EXISTS", "This restaurant slug is already in use.");
    }

    private static ApiException notFound() {
        return ApiException.notFound("RESTAURANT_NOT_FOUND", "No restaurant is owned by this account.");
    }
}
