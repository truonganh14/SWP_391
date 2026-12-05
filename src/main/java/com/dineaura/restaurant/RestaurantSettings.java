package com.dineaura.restaurant;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RestaurantSettings {
    private String currency = "VND";
    private String timezone = "Asia/Ho_Chi_Minh";
    private Number taxRate = 10;
}
