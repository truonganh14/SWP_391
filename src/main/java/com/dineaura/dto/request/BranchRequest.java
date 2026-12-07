package com.dineaura.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Owner tao / cap nhat chi nhanh. openingHours = null khi cap nhat nghia la giu nguyen. */
public record BranchRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 300) String address,
        @Size(max = 30) String phone,
        List<@Valid OpeningHourRequest> openingHours
) {
    public record OpeningHourRequest(
            @NotBlank @Size(max = 20) String dayOfWeek,
            @NotBlank @Pattern(regexp = "^\\d{1,2}:\\d{2}$", message = "phai co dang HH:mm") String openTime,
            @NotBlank @Pattern(regexp = "^\\d{1,2}:\\d{2}$", message = "phai co dang HH:mm") String closeTime
    ) {
    }
}
