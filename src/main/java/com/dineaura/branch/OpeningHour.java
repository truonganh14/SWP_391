package com.dineaura.branch;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OpeningHour {
    private DayOfWeek dayOfWeek;
    private String openTime;
    private String closeTime;
}
