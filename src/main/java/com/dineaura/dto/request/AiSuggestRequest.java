package com.dineaura.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Yeu cau goi y mon cua khach ({@code POST /api/customer/ai/suggest/}). {@code prompt} la doan van frontend ghep
 * tu lua chon cua khach (tam trang, do doi, che do an, ghi chu, cau hoi tiep theo); vang mat thi tra mon pho bien.
 */
public record AiSuggestRequest(
        @NotBlank(message = "restaurantId is required") String restaurantId,
        @NotBlank(message = "branchId is required") String branchId,
        String prompt
) {
}
