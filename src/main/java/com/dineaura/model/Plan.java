package com.dineaura.model;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Goi dich vu do Super Admin quan ly. Owner chon mot goi de dang ky cho nha hang cua minh. */
@Getter
@Setter
@Document("plans")
public class Plan extends BaseDocument {
    private String name;
    private String description;

    /** Gia theo {@link #currency} (VND khong co phan le nen dung so nguyen). */
    private long price;
    private String currency = "VND";

    /** Thoi han cua mot ky dang ky, tinh theo ngay (vd 30 = thang, 365 = nam). */
    private int durationDays;

    private List<String> features = new ArrayList<>();

    /**
     * Ma tinh nang goi cho phep (vd "KDS", "REPORTS", "ONLINE_PAYMENT"), dung voi @RequirePlan(permissions = ...)
     * de khoa API theo goi. Khac "features" chi la dong mo ta hien thi.
     */
    private Set<String> permissions = new LinkedHashSet<>();

    /** Gioi han theo goi. {@code null} = khong gioi han. */
    private Integer maxBranches;
    private Integer maxTables;
    private Integer maxStaff;

    /** Dang mo ban (Owner nhin thay va dang ky duoc). Boolean de getIsActive() giong nhau tren moi IDE (xem User). */
    private Boolean isActive = true;

    /** Xoa mem: giu lai de cac dang ky/subscription cu van tham chieu duoc. */
    private Boolean isDeleted = false;
}
