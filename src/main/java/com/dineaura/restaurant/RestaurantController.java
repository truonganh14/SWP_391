package com.dineaura.restaurant;

import com.dineaura.common.ApiResponse;
import com.dineaura.ratelimit.RateLimit;
import com.dineaura.restaurant.dto.DefaultBankAccountRequest;
import com.dineaura.restaurant.dto.DefaultBankAccountResponse;
import com.dineaura.restaurant.dto.RestaurantProfileRequest;
import com.dineaura.restaurant.dto.RestaurantResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.groups.Default;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Restaurant")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "Missing or invalid access token",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = RestaurantController.ErrorBody.class),
                        examples = @ExampleObject(value = """
                                {"code":401,"success":false,"message":"Ban chua dang nhap.","errorCode":"NOT_LOGGED_IN"}
                                """))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
                description = "Owner role required or tenant access denied",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = RestaurantController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Unexpected error",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = RestaurantController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "Database unavailable",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = RestaurantController.ErrorBody.class)))
})
@RestController
@RequestMapping(path = "/api/restaurants", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class RestaurantController {
    private static final String CREATED = """
            {"code":201,"success":true,"message":"Restaurant created successfully",
             "data":{"id":"6748762d9758a962e4dfbd81","name":"Bếp Nhà","slug":"bep-nha","status":"active",
             "settings":{"currency":"VND","timezone":"Asia/Ho_Chi_Minh","taxRate":10}}}
            """;
    private static final String PROFILE = """
            {"code":200,"success":true,"message":"Success",
             "data":{"id":"6748762d9758a962e4dfbd81","name":"Bếp Nhà","slug":"bep-nha","status":"active",
             "settings":{"currency":"VND","timezone":"Asia/Ho_Chi_Minh","taxRate":8}}}
            """;
    private static final String BANK_ACCOUNT = """
            {"code":200,"success":true,"message":"Success",
             "data":{"bankName":"Ngân hàng mẫu","accountName":"NGUYEN VAN A","bankPin":"970400",
             "maskedAccountNumber":"****7890","cassoConfigured":true}}
            """;
    private final RestaurantService restaurants;

    @Operation(summary = "Create a restaurant",
            description = "Creates the signed-in owner's restaurant and activates a one-month starter trial. "
                    + "Name is required. An omitted slug is generated.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CreateProfileBody.class),
                            examples = @ExampleObject(value = """
                                    {"name":"Bếp Nhà","settings":{"taxRate":10}}
                                    """))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Restaurant created",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProfileBody.class),
                    examples = @ExampleObject(value = CREATED)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid profile",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
            description = "Owner already has a restaurant, association changed, or slug already exists",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/")
    public ResponseEntity<Map<String, Object>> create(
            @Validated({Default.class, RestaurantProfileRequest.Create.class}) @RequestBody
            RestaurantProfileRequest request) {
        return ApiResponse.of(HttpStatus.CREATED, "Restaurant created successfully", restaurants.create(request));
    }

    @Operation(summary = "Get the owned restaurant",
            description = "Returns the restaurant from the authenticated owner's tenant scope.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Owned restaurant",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProfileBody.class),
                    examples = @ExampleObject(value = PROFILE)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "No owned restaurant",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @PreAuthorize("hasRole('OWNER')")
    @GetMapping("/owned")
    public ResponseEntity<Map<String, Object>> owned() {
        return ApiResponse.ok(restaurants.owned());
    }

    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/owned/trial")
    public ResponseEntity<Map<String, Object>> activateTrial() {
        return ApiResponse.ok(restaurants.activateTrial());
    }

    @PreAuthorize("hasRole('OWNER')")
    @GetMapping("/owned/plans")
    public ResponseEntity<Map<String, Object>> ownedPlans() {
        return ApiResponse.ok(restaurants.ownedPlans());
    }

    record PlanCheckoutRequest(@NotNull @Pattern(regexp = "[0-9a-fA-F]{24}") String planId,
                               @NotNull @Min(1) @Max(36) Integer months) {}

    @PreAuthorize("hasRole('OWNER')")
    @GetMapping("/owned/plan-payments")
    public ResponseEntity<Map<String, Object>> planPayments() {
        return ApiResponse.ok(restaurants.subscriptionPayments());
    }

    @PreAuthorize("hasRole('OWNER')")
    @PostMapping("/owned/plan-payments")
    public ResponseEntity<Map<String, Object>> beginPlanPayment(@Valid @RequestBody PlanCheckoutRequest request) {
        return ApiResponse.ok(restaurants.beginSubscriptionPayment(request.planId().toLowerCase(java.util.Locale.ROOT),
                request.months()));
    }

    @Operation(summary = "Update the owned restaurant",
            description = "Updates supplied profile fields in the authenticated owner's tenant scope.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = RestaurantProfileRequest.class),
                            examples = @ExampleObject(value = """
                                    {"settings":{"taxRate":8}}
                                    """))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Updated restaurant",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProfileBody.class),
                    examples = @ExampleObject(value = PROFILE)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid profile",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "No owned restaurant",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Slug already exists",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @PreAuthorize("hasRole('OWNER')")
    @PutMapping("/")
    public ResponseEntity<Map<String, Object>> update(@Valid @RequestBody RestaurantProfileRequest request) {
        return ApiResponse.ok(restaurants.update(request));
    }

    // Lấy tài khoản ngân hàng mặc định đã che số của nhà hàng
    @Operation(summary = "Get the owned restaurant's default bank account",
            description = "Owner only. Returns masked account details, or null if unconfigured.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Default bank account",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = BankAccountBody.class),
                    examples = @ExampleObject(value = BANK_ACCOUNT)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "RESTAURANT_NOT_FOUND",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @PreAuthorize("hasRole('OWNER')")
    @GetMapping("/bank-account")
    public ResponseEntity<Map<String, Object>> defaultBankAccount() {
        return bankResponse(restaurants.defaultBankAccount());
    }

    record BankLookupRequest(@NotNull @Pattern(regexp = "[0-9]{6}") String bankPin,
                             @NotNull @Pattern(regexp = "[0-9]{6,19}") String accountNumber) {}

    // Tra cứu tên chủ tài khoản ngân hàng qua dịch vụ Casso từ mã BIN và số tài khoản
    @PreAuthorize("hasRole('OWNER')")
    @RateLimit(limit = 20, windowSeconds = 60)
    @PostMapping("/bank-account/lookup")
    public ResponseEntity<Map<String, Object>> lookupBankAccountName(@Valid @RequestBody BankLookupRequest request) {
        String name = restaurants.lookupBankAccountName(request.bankPin(), request.accountNumber());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.body(HttpStatus.OK, "Success", Map.of("accountName", name)));
    }

    // Cập nhật tài khoản ngân hàng mặc định và khóa Casso cho nhà hàng
    @Operation(summary = "Replace default bank account details for the owned restaurant",
            description = "Owner only. An optional Casso token is write-only and encrypted before storage. Omitting it preserves the existing token.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = DefaultBankAccountRequest.class),
                            examples = @ExampleObject(value = """
                                    {"bankName":"Ngân hàng mẫu","accountName":"NGUYEN VAN A","accountNumber":"001234567890","bankPin":"970400"}
                                    """))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Updated default bank account",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = BankAccountBody.class),
                    examples = @ExampleObject(value = BANK_ACCOUNT)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "VALIDATION_ERROR, BAD_REQUEST, or INVALID_CASSO_TOKEN",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "RESTAURANT_NOT_FOUND",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "CASSO_KEY_UNAVAILABLE or DATABASE_UNAVAILABLE",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorBody.class)))
    @PreAuthorize("hasRole('OWNER')")
    @PutMapping(path = "/bank-account", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> updateDefaultBankAccount(@Valid @RequestBody DefaultBankAccountRequest request) {
        return bankResponse(restaurants.updateDefaultBankAccount(request));
    }

    // Trả về phản hồi tài khoản ngân hàng mặc định kèm header không lưu cache
    private static ResponseEntity<Map<String, Object>> bankResponse(DefaultBankAccountResponse account) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.body(HttpStatus.OK, "Success", account));
    }

    // Swagger schemas for create-only validation and the envelopes produced by ApiResponse.
    @Schema(allOf = RestaurantProfileRequest.class, requiredProperties = "name")
    interface CreateProfileBody {}

    record ProfileBody(int code, boolean success, String message, RestaurantResponse data) {}
    record BankAccountBody(int code, boolean success, String message, DefaultBankAccountResponse data) {}

    record ErrorBody(int code, boolean success, String message, String errorCode) {}
}
