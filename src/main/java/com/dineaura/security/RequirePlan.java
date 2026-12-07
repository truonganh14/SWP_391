package com.dineaura.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Gan len controller / method: nha hang cua nguoi goi phai co goi dich vu CON HAN (va, neu khai bao
 * {@link #permissions()}, goi phai bao gom du cac tinh nang do). Super Admin khong bi kiem tra.
 *
 * <pre>
 * &#64;RequirePlan                            // chi can goi con han
 * &#64;RequirePlan(permissions = "KDS")       // goi con han va co tinh nang KDS
 * </pre>
 *
 * Loi tra ve: 403 voi errorCode NO_RESTAURANT, RESTAURANT_INACTIVE (nha hang bi Super Admin khoa), NO_ACTIVE_PLAN
 * (chua tung co goi), PLAN_EXPIRED (goi het han) hoac PLAN_FEATURE_NOT_INCLUDED (goi khong co tinh nang). Xem {@link PlanGuardInterceptor}.
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePlan {
    /** Ma tinh nang bat buoc (khong phan biet hoa thuong), de trong = chi can goi con han. */
    String[] permissions() default {};
}
