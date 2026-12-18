package com.dineaura.tasknotif;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Loai thong bao hien o nut chuong admin-fe (BR4-27). */
@Getter
@RequiredArgsConstructor
public enum TaskNotifType {
    CUSTOMER_CALL("Khách gọi nhân viên"),
    NEW_ORDER("Đơn mới"),
    ORDER_READY("Món đã xong"),
    LOW_STOCK("Tồn kho thấp");

    private final String title;
}
