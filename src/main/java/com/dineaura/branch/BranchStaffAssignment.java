package com.dineaura.branch;

import com.dineaura.common.BaseDocument;
import com.dineaura.user.Role;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.Instant;

/**
 * WF2-owned branch assignment metadata.
 * Stores relational assignment lifecycle (ACTIVE/REMOVED, assignedAt, removedAt) without duplicating
 * WF1 User credentials, profile PII, or account status.
 */
@Getter
@Setter
@Document(collection = "branch_staff_assignments")
@CompoundIndex(
        name = "uq_branch_staff_assignment",
        def = "{'restaurantId': 1, 'branchId': 1, 'userId': 1}",
        unique = true
)
public class BranchStaffAssignment extends BaseDocument {
    @Field(targetType = FieldType.OBJECT_ID)
    private String restaurantId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String branchId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String userId;

    private Role role;
    private BranchAssignmentStatus status = BranchAssignmentStatus.ACTIVE;
    private Instant assignedAt;

    @Field(targetType = FieldType.OBJECT_ID)
    private String assignedBy;

    private Instant removedAt;

    @Field(targetType = FieldType.OBJECT_ID)
    private String removedBy;
}
