package com.dineaura.plan;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Dat len controller / method de bat buoc goi cua nha hang co du quyen tinh nang.
 * Vi du (WF3): {@code @RequirePlan("manage_menu")}. Thieu quyen thi tra 403 PLAN_FEATURE_NOT_INCLUDED.
 * Danh sach quyen: {@link Plan#RIGHTS}.
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePlan {
    String[] value() default {};
}
