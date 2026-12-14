package com.dineaura.plan;

import lombok.Getter;
import lombok.Setter;

/** Anh chup goi tai thoi diem yeu cau/kich hoat: sua hay xoa goi sau do khong lam doi lich su. */
@Getter
@Setter
public class PlanSnapshot {
    private String planId;
    private String name;
    private Integer numberOfBranch;
    private Integer numberOfMonths;
    /** Gia theo bang gia cua goi cho so thang nay; null neu ADMIN chon so thang ngoai bang gia. */
    private Long price;

    static PlanSnapshot of(Plan plan, int months) {
        PlanSnapshot s = new PlanSnapshot();
        s.setPlanId(plan.getId());
        s.setName(plan.getName());
        s.setNumberOfBranch(plan.getNumberOfBranch());
        s.setNumberOfMonths(months);
        if (plan.getPrice() != null) {
            plan.getPrice().stream().filter(p -> p.getNumberOfMonths() != null && p.getNumberOfMonths() == months)
                    .findFirst().ifPresent(p -> s.setPrice(p.getPrice()));
        }
        return s;
    }
}
