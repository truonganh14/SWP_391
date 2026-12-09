package com.dineaura.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Super Admin tu choi yeu cau, bat buoc kem ly do de Owner biet can sua gi. */
public record RejectRequest(@NotBlank @Size(max = 500) String reason) {
}
