package com.dineaura.dto.request;

import jakarta.validation.constraints.NotNull;

/** Body de bat / tat mot doi tuong (goi, chi nhanh...): { "isActive": true }. */
public record ActiveRequest(@NotNull Boolean isActive) {
}
