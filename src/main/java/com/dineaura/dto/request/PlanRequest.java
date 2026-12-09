package com.dineaura.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;

/** Tao / cap nhat goi. Cac gioi han de trong (null) nghia la khong gioi han. */
public record PlanRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 1000) String description,
        @NotNull @PositiveOrZero Long price,
        @Size(max = 10) String currency,
        @NotNull @Positive Integer durationDays,
        List<@NotBlank @Size(max = 200) String> features,
        /** Ma tinh nang (chu IN HOA, so, gach duoi), vd KDS, REPORTS. */
        Set<@NotBlank @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{1,39}$",
                message = "chi gom chu, so, gach duoi (2-40 ky tu)") String> permissions,
        @Positive Integer maxBranches,
        @Positive Integer maxTables,
        @Positive Integer maxStaff,
        Boolean isActive
) {
}
