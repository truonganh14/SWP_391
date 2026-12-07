package com.dineaura.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Owner chon goi va gui yeu cau dang ky. */
public record RegisterPlanRequest(
        @NotBlank String planId,
        @Size(max = 500) String note
) {
}
