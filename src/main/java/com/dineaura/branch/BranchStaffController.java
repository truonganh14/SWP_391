package com.dineaura.branch;

import com.dineaura.common.ApiException;
import com.dineaura.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/branches/{branchId}", produces = APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Branch Staff", description = "WF2-14 Branch Staff, Manager & KDS Account Management and Assignment API")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "Invalid JSON, field validation error, invalid ObjectId, or invalid role/status",
                content = @Content(schema = @Schema(implementation = BranchStaffController.ErrorBody.class),
                        examples = @ExampleObject(value = "{\"code\":400,\"success\":false,\"message\":\"Vai tro chi chap nhan MANAGER, STAFF hoac KDS.\",\"data\":null,\"errorCode\":\"INVALID_ROLE\"}"))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "Missing, invalid, or expired JWT access token",
                content = @Content(schema = @Schema(implementation = BranchStaffController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
                description = "Insufficient role permission, locked account, or disallowed action",
                content = @Content(schema = @Schema(implementation = BranchStaffController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
                description = "Branch or staff member not found in accessible tenant scope",
                content = @Content(schema = @Schema(implementation = BranchStaffController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
                description = "Duplicate email, assignment conflict, role conflict, inactive account, subscription expired, or concurrency conflict",
                content = @Content(schema = @Schema(implementation = BranchStaffController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500",
                description = "Unexpected server error",
                content = @Content(schema = @Schema(implementation = BranchStaffController.ErrorBody.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
                description = "MongoDB unavailable",
                content = @Content(schema = @Schema(implementation = BranchStaffController.ErrorBody.class)))
})
public class BranchStaffController {
    private static final String OWNER_OR_MANAGER = "hasAnyRole('OWNER','MANAGER')";
    private static final String OWNER_ONLY = "hasRole('OWNER')";

    private static final String STAFF_JSON = """
            {"userId":"6748762d9758a962e4dfbd90","id":"6748762d9758a962e4dfbd90","_id":"6748762d9758a962e4dfbd90",
             "fullName":"Nguyen Van A","name":"Nguyen Van A","email":"staff.a@dineaura.vn","phone":"0901234567",
             "avatar":null,"role":"STAFF","accountStatus":"ACTIVE","assignmentStatus":"ACTIVE",
             "branchId":"6748762d9758a962e4dfbd81","restaurantId":"6748762d9758a962e4dfbd80",
             "isVerified":true,"isFirstLogin":true,
             "assignedAt":"2026-12-08T07:00:00Z","removedAt":null,
             "createdAt":"2026-12-08T07:00:00Z","updatedAt":"2026-12-08T07:00:00Z"}
            """;

    private static final String PAGE_EXAMPLE = """
            {"code":200,"success":true,"message":"Success","data":[""" + STAFF_JSON + """
            ],"pagination":{"page":1,"limit":20,"total":1,"totalPages":1},"total":1}
            """;

    private static final String SINGLE_OK_EXAMPLE =
            "{\"code\":200,\"success\":true,\"message\":\"Success\",\"data\":" + STAFF_JSON + "}";

    private static final String CREATED_EXAMPLE =
            "{\"code\":201,\"success\":true,\"message\":\"Tao tai khoan nhan su thanh cong.\",\"data\":" + STAFF_JSON + "}";

    private final BranchStaffService staffService;

    @GetMapping("/staff")
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "List branch operational personnel",
            description = "Roles: OWNER (any branch in owned restaurant), MANAGER (assigned branch only). "
                    + "Returns MANAGER (from Branch.managerIds), STAFF, and KDS (from User.branchId) in the verified branch. "
                    + "Never exposes password hashes or tokens."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Paginated branch staff list",
            content = @Content(schema = @Schema(implementation = PageBody.class),
                    examples = @ExampleObject(value = PAGE_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> list(
            @PathVariable String branchId,
            @Parameter(description = "Filter by operational role: MANAGER, STAFF, or KDS")
            @RequestParam(required = false) String role,
            @Parameter(description = "Filter by WF1 account status: ACTIVE, INACTIVE, or BANNED")
            @RequestParam(required = false) String status,
            @Parameter(description = "Alias for status filter: ACTIVE, INACTIVE, or BANNED")
            @RequestParam(required = false) String accountStatus,
            @Parameter(description = "Filter by WF2 assignment status: ACTIVE (default), REMOVED, or ALL")
            @RequestParam(required = false) String assignmentStatus,
            @Parameter(description = "Case-insensitive search by fullName, email, or phone")
            @RequestParam(required = false) String search,
            @Parameter(description = "Alias for search query")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "1-based page number (default 1)")
            @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default 20, max 200)")
            @RequestParam(required = false) Integer limit
    ) {
        String effectiveStatus = pickSingleParam(status, accountStatus, "status", "accountStatus");
        String effectiveSearch = pickSingleParam(search, keyword, "search", "keyword");
        return ApiResponse.page(staffService.list(branchId, role, effectiveStatus, assignmentStatus,
                effectiveSearch, page, limit));
    }

    @GetMapping("/staff/candidates")
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "List assignable same-restaurant operational accounts",
            description = "Roles: OWNER (sees active MANAGER, STAFF, KDS not yet assigned to this branch), "
                    + "MANAGER (sees active STAFF/KDS unassigned or within managed branches). Strict tenant isolation."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Paginated candidate list",
            content = @Content(schema = @Schema(implementation = PageBody.class),
                    examples = @ExampleObject(value = PAGE_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> candidates(
            @PathVariable String branchId,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer limit
    ) {
        String effectiveSearch = pickSingleParam(search, keyword, "search", "keyword");
        return ApiResponse.page(staffService.listCandidates(branchId, role, effectiveSearch, page, limit));
    }

    @GetMapping("/staff/{userId}")
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "Get branch staff member detail",
            description = "Roles: OWNER or assigned MANAGER. Returns one operational account currently assigned to the branch."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Staff member details",
            content = @Content(schema = @Schema(implementation = SingleBody.class),
                    examples = @ExampleObject(value = SINGLE_OK_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> detail(@PathVariable String branchId, @PathVariable String userId) {
        return ApiResponse.ok(staffService.getDetail(branchId, userId));
    }

    @PostMapping(value = "/staff", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "Create operational account and assign to branch",
            description = "Roles: OWNER can create MANAGER, STAFF, or KDS; assigned MANAGER can create STAFF or KDS only. "
                    + "Requires an explicit initial password (6-72 chars, <=72 UTF-8 bytes) hashed via WF1 BCrypt and never returned or logged; "
                    + "auto-generated temporary passwords are disabled until WF1 delivers an email/invite channel. "
                    + "Sets isFirstLogin=true and ignores client-supplied ownerId/restaurantId/passwordHash."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Account created and assigned",
            content = @Content(schema = @Schema(implementation = SingleBody.class),
                    examples = @ExampleObject(value = CREATED_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> create(
            @PathVariable String branchId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    schema = @Schema(implementation = BranchStaffRequest.Create.class),
                    examples = @ExampleObject(value = """
                            {"fullName":"Nguyen Van A","email":"staff.a@dineaura.vn","password":"StaffPass123","phone":"0901234567","role":"STAFF"}
                            """)))
            @Valid @RequestBody BranchStaffRequest.Create request
    ) {
        return ApiResponse.of(HttpStatus.CREATED, "Tao tai khoan nhan su thanh cong.",
                staffService.create(branchId, request));
    }

    @PutMapping(value = "/staff/{userId}", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "Update branch staff info and allowed assignment fields",
            description = "Roles: OWNER (MANAGER/STAFF/KDS in branch), assigned MANAGER (STAFF/KDS profile only). "
                    + "Atomically updates WF1 profile fields via UserService. Only OWNER may switch peer roles STAFF<->KDS; "
                    + "MANAGER cannot change any role (403 FORBIDDEN). Optionally transfers an active STAFF/KDS to targetBranchId. "
                    + "Refuses to modify Super Admin BANNED accounts, refuses to transfer INACTIVE accounts, and never accepts ownerId, restaurantId, email change, or role escalation."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Updated staff record",
            content = @Content(schema = @Schema(implementation = SingleBody.class),
                    examples = @ExampleObject(value = SINGLE_OK_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> update(
            @PathVariable String branchId,
            @PathVariable String userId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    schema = @Schema(implementation = BranchStaffRequest.Update.class),
                    examples = @ExampleObject(value = """
                            {"fullName":"Nguyen Van B","phone":"0912345678","role":"KDS"}
                            """)))
            @Valid @RequestBody BranchStaffRequest.Update request
    ) {
        return ApiResponse.ok(staffService.update(branchId, userId, request), "Cap nhat nhan su thanh cong.");
    }

    @PutMapping(value = "/manager", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER_ONLY)
    @Operation(
            summary = "Assign existing Manager to branch",
            description = "Role: OWNER only. Assigns an existing active MANAGER in the same restaurant to Branch.managerIds. "
                    + "Supports multi-branch Managers without overwriting existing branch managers. Returns 409 USER_ALREADY_ASSIGNED if already assigned."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Manager assigned to branch",
            content = @Content(schema = @Schema(implementation = SingleBody.class),
                    examples = @ExampleObject(value = SINGLE_OK_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> assignManager(
            @PathVariable String branchId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    schema = @Schema(implementation = BranchStaffRequest.AssignManager.class),
                    examples = @ExampleObject(value = "{\"managerId\":\"6748762d9758a962e4dfbd90\"}")))
            @Valid @RequestBody BranchStaffRequest.AssignManager request
    ) {
        return ApiResponse.ok(staffService.assignManager(branchId, request), "Phan cong quan ly thanh cong.");
    }

    @PostMapping("/staff/{userId}/assignment")
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "Assign existing operational user to branch",
            description = "Roles: OWNER (MANAGER, STAFF, KDS), assigned MANAGER (STAFF, KDS only). "
                    + "Assigns an existing active same-tenant user to the branch. "
                    + "For STAFF/KDS already assigned to another branch, returns 409 ASSIGNMENT_CONFLICT unless transfer=true is explicitly requested by an authorized actor."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "User assigned to branch",
            content = @Content(schema = @Schema(implementation = SingleBody.class),
                    examples = @ExampleObject(value = SINGLE_OK_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> assignStaff(
            @PathVariable String branchId,
            @PathVariable String userId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = false, content = @Content(
                    schema = @Schema(implementation = BranchStaffRequest.AssignStaff.class),
                    examples = @ExampleObject(value = "{\"role\":\"STAFF\",\"transfer\":false}")))
            @Valid @RequestBody(required = false) BranchStaffRequest.AssignStaff request
    ) {
        return ApiResponse.ok(staffService.assignStaff(branchId, userId, request), "Phan cong nhan su thanh cong.");
    }

    @DeleteMapping("/staff/{userId}/assignment")
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "Remove operational user assignment from branch",
            description = "Roles: OWNER (MANAGER, STAFF, KDS), assigned MANAGER (STAFF, KDS only). "
                    + "Revokes branch assignment only (pulls from Branch.managerIds or unsets User.branchId) and marks assignmentStatus=REMOVED. "
                    + "Does NOT delete the user and does NOT lock the WF1 user account."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch assignment removed",
            content = @Content(schema = @Schema(implementation = SingleBody.class),
                    examples = @ExampleObject(value = SINGLE_OK_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> removeAssignment(
            @PathVariable String branchId,
            @PathVariable String userId
    ) {
        return ApiResponse.ok(staffService.removeAssignment(branchId, userId), "Go phan cong nhan su thanh cong.");
    }

    @PatchMapping(value = "/staff/{userId}/status", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize(OWNER_OR_MANAGER)
    @Operation(
            summary = "Lock or unlock operational account via WF1 policy",
            description = "Roles: OWNER (MANAGER, STAFF, KDS in branch), assigned MANAGER (STAFF, KDS only). "
                    + "Delegates account status toggle (ACTIVE <-> INACTIVE strictly matching WF1 User.status) to WF1 UserService. "
                    + "Cannot lock self, cannot override Super Admin BANNED accounts (403 ACCOUNT_BANNED_BY_ADMIN), "
                    + "requires confirmMultiBranch=true when locking a multi-branch MANAGER (409 MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION), "
                    + "and preserves branch assignment integrity."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Account status updated",
            content = @Content(schema = @Schema(implementation = SingleBody.class),
                    examples = @ExampleObject(value = SINGLE_OK_EXAMPLE)))
    public ResponseEntity<Map<String, Object>> updateStatus(
            @PathVariable String branchId,
            @PathVariable String userId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    schema = @Schema(implementation = BranchStaffRequest.StatusUpdate.class),
                    examples = @ExampleObject(value = "{\"accountStatus\":\"INACTIVE\"}")))
            @Valid @RequestBody BranchStaffRequest.StatusUpdate request
    ) {
        BranchStaffResponse updated = staffService.updateAccountStatus(branchId, userId, request);
        String message = "ACTIVE".equals(updated.accountStatus())
                ? "Mo khoa tai khoan thanh cong."
                : "Khoa tai khoan thanh cong.";
        return ApiResponse.ok(updated, message);
    }

    private static String pickSingleParam(String primary, String alias, String primaryName, String aliasName) {
        boolean hasPrimary = primary != null && !primary.isBlank();
        boolean hasAlias = alias != null && !alias.isBlank();
        if (hasPrimary && hasAlias && !primary.trim().equalsIgnoreCase(alias.trim())) {
            throw ApiException.badRequest("INVALID_REQUEST",
                    "Tham so " + primaryName + " va " + aliasName + " khong duoc mau thuan nhau.");
        }
        return hasPrimary ? primary : (hasAlias ? alias : null);
    }

    record PageBody(int code, boolean success, String message, List<BranchStaffResponse> data,
                    Map<String, Object> pagination, long total) {}

    record SingleBody(int code, boolean success, String message, BranchStaffResponse data) {}

    record ErrorBody(int code, boolean success, String message, Void data, String errorCode) {}
}
