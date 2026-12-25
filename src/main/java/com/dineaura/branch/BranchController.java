package com.dineaura.branch;

import com.dineaura.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Map;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/branches", produces = APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Branch")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "Invalid JSON, field or ObjectId", content = @Content(schema = @Schema(implementation = BranchController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "Missing or invalid access token", content = @Content(schema = @Schema(implementation = BranchController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
                description = "Role, tenant or plan does not permit the operation", content = @Content(schema = @Schema(implementation = BranchController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
                description = "Resource unavailable in the accessible scope", content = @Content(schema = @Schema(implementation = BranchController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500",
                description = "Unexpected server error", content = @Content(schema = @Schema(implementation = BranchController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
                description = "MongoDB unavailable", content = @Content(schema = @Schema(implementation = BranchController.ErrorBody.class)))
})
public class BranchController {
    private static final String OWNED_OR_ASSIGNED = "hasAnyRole('OWNER','MANAGER')";
    private static final String OWNER = "hasRole('OWNER')";
    private static final String BRANCH_JSON = """
            {"id":"6748762d9758a962e4dfbd81","_id":"6748762d9758a962e4dfbd81",
             "restaurantId":"6748762d9758a962e4dfbd80","name":"Riverside","address":"18 Nguyen Hue",
             "phone":"0901234567","managerIds":[],"isActive":true,"isDeleted":false,"isSeed":false,
             "autoAssignNewMenuItems":false,
             "openningHours":[{"dayOfWeek":"Monday","openTime":"09:00","closeTime":"18:00"}],
             "customBankAccount":null,"createdAt":"2026-01-01T08:00:00Z","updatedAt":"2026-01-01T08:00:00Z"}
            """;
    private static final String SUCCESS_JSON_PREFIX = "{\"code\":200,\"success\":true,\"message\":\"Success\",\"data\":";
    private static final String DUPLICATE_BRANCH_JSON = """
            {"code":409,"success":false,"message":"A branch already has this name.","data":null,"errorCode":"DUPLICATE_BRANCH"}
            """;
    private static final String BRANCH_BANK_ACCOUNT_JSON = """
            {"code":200,"success":true,"message":"Success",
             "data":{"branchId":"6748762d9758a962e4dfbd81","source":"CUSTOM","hasCustomBankAccount":true,
             "usingDefaultBankAccount":false,"configured":true,
             "effectiveAccount":{"bankName":"Ngân hàng chi nhánh mẫu","accountName":"NGUYEN VAN B","bankPin":"970415","maskedAccountNumber":"****3210","cassoConfigured":true},
             "customAccount":{"bankName":"Ngân hàng chi nhánh mẫu","accountName":"NGUYEN VAN B","bankPin":"970415","maskedAccountNumber":"****3210","cassoConfigured":true},
             "defaultAccount":{"bankName":"Ngân hàng mẫu","accountName":"NGUYEN VAN A","bankPin":"970400","maskedAccountNumber":"****7890","cassoConfigured":true}}}
            """;
    private static final String BRANCH_BANK_INHERITED_JSON = """
            {"code":200,"success":true,"message":"Success",
             "data":{"branchId":"6748762d9758a962e4dfbd81","source":"INHERITED","hasCustomBankAccount":false,
             "usingDefaultBankAccount":true,"configured":true,
             "effectiveAccount":{"bankName":"Ngân hàng mẫu","accountName":"NGUYEN VAN A","bankPin":"970400","maskedAccountNumber":"****7890","cassoConfigured":true},
             "customAccount":null,
             "defaultAccount":{"bankName":"Ngân hàng mẫu","accountName":"NGUYEN VAN A","bankPin":"970400","maskedAccountNumber":"****7890","cassoConfigured":true}}}
            """;
    private static final String BRANCH_WRITE_CONFLICT = "Duplicate name, state, subscription or concurrency conflict";
    private final BranchService branches;
    private final BranchBankAccountService bankAccounts;

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
            description = "A state, subscription or concurrency conflict prevented the operation",
            content = @Content(schema = @Schema(implementation = ErrorBody.class), examples = @ExampleObject(
                    value = "{\"code\":409,\"success\":false,\"message\":\"The subscription has expired.\",\"data\":null,\"errorCode\":\"SUBSCRIPTION_EXPIRED\"}")))
    private @interface BranchConflictResponse {}

    @GetMapping("/")
    @PreAuthorize(OWNED_OR_ASSIGNED)
    @BranchConflictResponse
    @Operation(summary = "List branches", description = "Lists the owner's branches or the manager's assigned branches, including inactive branches.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Accessible branches",
            content = @Content(schema = @Schema(implementation = ListBody.class),
                    examples = @ExampleObject(value = SUCCESS_JSON_PREFIX + "[" + BRANCH_JSON + "]}")))
    public ResponseEntity<Map<String, Object>> list() {
        return ApiResponse.ok(branches.list(), "Branches fetched successfully!");
    }

    @PostMapping(value = "/", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER)
    @Operation(summary = "Create branch", description = "Creates a branch in the authenticated owner's active restaurant if its subscription has a free slot. "
            + "Names are trimmed and case-sensitive. Each name is unique within that restaurant, including soft-deleted branches.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Created branch",
            content = @Content(schema = @Schema(implementation = BranchBody.class),
                    examples = @ExampleObject(value = "{\"code\":201,\"success\":true,\"message\":\"Branch created successfully!\",\"data\":" + BRANCH_JSON + "}")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = BRANCH_WRITE_CONFLICT,
            content = @Content(schema = @Schema(implementation = ErrorBody.class),
                    examples = @ExampleObject(name = "DUPLICATE_BRANCH", value = DUPLICATE_BRANCH_JSON)))
    public ResponseEntity<Map<String, Object>> create(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    schema = @Schema(implementation = BranchRequest.class),
                    examples = @ExampleObject(value = """
                            {"name":"Riverside","address":"18 Nguyen Hue","phone":"0901234567",
                             "openningHours":[{"dayOfWeek":"Monday","openTime":"09:00","closeTime":"18:00"}]}
                            """)))
            @RequestBody @Validated({Default.class, BranchRequest.Create.class}) BranchRequest request) {
        return ApiResponse.of(HttpStatus.CREATED, "Branch created successfully!", branches.create(request));
    }

    @PostMapping(value = "/managers", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER)
    @BranchConflictResponse
    @Operation(summary = "Assign branch manager", description = "Adds an active Manager from the same restaurant. A Manager can manage multiple branches.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Manager assigned",
            content = @Content(schema = @Schema(implementation = MessageBody.class),
                    examples = @ExampleObject(value = "{\"code\":200,\"success\":true,\"message\":\"New manager added successfully!\",\"data\":null}")))
    public ResponseEntity<Map<String, Object>> addManager(@RequestBody @Valid BranchRequest.Assignment request) {
        branches.addManager(request);
        return ApiResponse.message("New manager added successfully!");
    }

    @GetMapping("/{id}")
    @PreAuthorize(OWNED_OR_ASSIGNED)
    @BranchConflictResponse
    @Operation(summary = "Get branch details", description = "Returns one accessible branch, including inactive branches, with a public bank-account summary.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch details",
            content = @Content(schema = @Schema(implementation = BranchBody.class),
                    examples = @ExampleObject(value = SUCCESS_JSON_PREFIX + BRANCH_JSON + "}")))
    public ResponseEntity<Map<String, Object>> detail(@PathVariable String id) {
        return ApiResponse.ok(branches.detail(id), "Branch fetched successfully!");
    }

    @PutMapping(value = "/{id}", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNED_OR_ASSIGNED)
    @Operation(summary = "Update branch", description = "Updates supplied operational fields and branch menu automation settings. New branches default to autoAssignNewMenuItems=false. Only the owner can change bank-account details. "
            + "Omitting the name or supplying the current name keeps it. A new name follows the same restaurant-wide uniqueness rule as creation.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Updated branch",
            content = @Content(schema = @Schema(implementation = BranchBody.class),
                    examples = @ExampleObject(value = SUCCESS_JSON_PREFIX + BRANCH_JSON + "}")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = BRANCH_WRITE_CONFLICT,
            content = @Content(schema = @Schema(implementation = ErrorBody.class),
                    examples = @ExampleObject(name = "DUPLICATE_BRANCH", value = DUPLICATE_BRANCH_JSON)))
    public ResponseEntity<Map<String, Object>> update(@PathVariable String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    schema = @Schema(implementation = BranchRequest.class),
                    examples = @ExampleObject(value = "{\"phone\":\"0901234567\"}")))
            @RequestBody @Valid BranchRequest request) {
        return ApiResponse.ok(branches.update(id, request), "Branch updated successfully!");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(OWNER)
    @BranchConflictResponse
    @Operation(summary = "Delete branch", description = "Soft-deletes an owned branch after checking for dependent records.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch soft-deleted",
            content = @Content(schema = @Schema(implementation = MessageBody.class),
                    examples = @ExampleObject(value = "{\"code\":200,\"success\":true,\"message\":\"Branch deleted successfully!\",\"data\":null}")))
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
        branches.delete(id);
        return ApiResponse.message("Branch deleted successfully!");
    }

    @PutMapping(value = "/{id}/status", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER)
    @BranchConflictResponse
    @Operation(summary = "Change branch activity", description = "Deactivates or reactivates an owned branch. A deactivated branch still counts toward the creation quota.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch status recorded",
            content = @Content(schema = @Schema(implementation = MessageBody.class),
                    examples = @ExampleObject(value = "{\"code\":200,\"success\":true,\"message\":\"Branch deactivated successfully!\",\"data\":null}")))
    public ResponseEntity<Map<String, Object>> status(@PathVariable String id, @RequestBody @Valid BranchRequest.Status request) {
        branches.setStatus(id, request.isActive());
        return ApiResponse.message(request.isActive() ? "Branch activated successfully!" : "Branch deactivated successfully!");
    }

    // Lấy cấu hình tài khoản ngân hàng và trạng thái kế thừa của chi nhánh
    @GetMapping("/{branchId}/bank-account")
    @PreAuthorize(OWNED_OR_ASSIGNED)
    @Operation(summary = "Get branch bank account configuration",
            description = "Owner or assigned manager. Returns the branch's masked custom account, restaurant default account, and effective source (CUSTOM, INHERITED, or NONE) without exposing secrets.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch bank account configuration",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = BranchBankAccountBody.class),
                    examples = @ExampleObject(value = BRANCH_BANK_ACCOUNT_JSON)))
    public ResponseEntity<Map<String, Object>> bankAccount(@PathVariable String branchId) {
        return bankAccountResponse(bankAccounts.get(branchId));
    }

    // Cấu hình hoặc cập nhật tài khoản ngân hàng riêng cho chi nhánh
    @PutMapping(value = "/{branchId}/bank-account", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER)
    @Operation(summary = "Configure or update branch custom bank account",
            description = "Owner only. Saves a custom bank account for the verified branch. Optional Casso token is write-only and encrypted with AES-256-GCM before storage. Omitting bankPin or cassoSecretToken preserves existing branch values. Does not affect the restaurant default bank account.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = BranchBankAccountRequest.class),
                            examples = @ExampleObject(value = """
                                    {"bankName":"Ngân hàng chi nhánh mẫu","accountName":"NGUYEN VAN B","accountNumber":"009876543210","bankPin":"970415"}
                                    """))))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Updated branch bank account",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = BranchBankAccountBody.class),
                    examples = @ExampleObject(value = BRANCH_BANK_ACCOUNT_JSON)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "CASSO_KEY_UNAVAILABLE or DATABASE_UNAVAILABLE",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorBody.class)))
    public ResponseEntity<Map<String, Object>> updateBankAccount(@PathVariable String branchId,
            @Valid @RequestBody BranchBankAccountRequest request) {
        return bankAccountResponse(bankAccounts.update(branchId, request));
    }

    // Xóa tài khoản ngân hàng riêng của chi nhánh để quay về kế thừa mặc định nhà hàng
    @DeleteMapping("/{branchId}/bank-account")
    @PreAuthorize(OWNER)
    @Operation(summary = "Remove branch custom bank account and revert to restaurant default",
            description = "Owner only. Clears branches.customBankAccount so the branch inherits the restaurant default bank account if configured. Does not modify the restaurant default bank account or payment history.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch custom bank account cleared",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = BranchBankAccountBody.class),
                    examples = @ExampleObject(value = BRANCH_BANK_INHERITED_JSON)))
    public ResponseEntity<Map<String, Object>> clearBankAccount(@PathVariable String branchId) {
        return bankAccountResponse(bankAccounts.clear(branchId));
    }

    // Trả về phản hồi cấu hình ngân hàng chi nhánh kèm header không lưu cache
    private static ResponseEntity<Map<String, Object>> bankAccountResponse(BranchBankAccountResponse account) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.body(HttpStatus.OK, "Success", account));
    }

    record ListBody(int code, boolean success, String message, List<BranchResponse<BranchResponse.Manager>> data) {}
    record BranchBody(int code, boolean success, String message, BranchResponse<String> data) {}
    record BranchBankAccountBody(int code, boolean success, String message, BranchBankAccountResponse data) {}
    record MessageBody(int code, boolean success, String message, Void data) {}
    record ErrorBody(int code, boolean success, String message, Void data, String errorCode) {}
}
