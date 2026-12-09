package com.dineaura.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateGuestRequest(@NotBlank @Size(max = 50) String name) {
}
