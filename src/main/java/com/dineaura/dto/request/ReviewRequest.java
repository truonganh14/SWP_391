package com.dineaura.dto.request;

import jakarta.validation.constraints.Size;

/**
 * Super Admin duyet yeu cau: ghi chu va thong tin thanh toan (tuy chon). paymentMethod la mot trong
 * bank_transfer, cash, momo, vnpay, other, free; de trong thi mac dinh "free" (goi 0 dong) hoac "other".
 */
public record ReviewRequest(
        @Size(max = 500) String note,
        @Size(max = 30) String paymentMethod,
        @Size(max = 100) String paymentReference
) {
}
