package com.dineaura.restaurant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

/** Tai khoan ngan hang nhan tien (dung chung cho Restaurant va Branch). */
@Getter
@Setter
public class BankAccount {
    private String bankPin;
    private String bankName;
    private String accountName;
    private String accountNumber;

    @JsonIgnore
    private String cassoSecretToken;
    @JsonIgnore
    private String iv;
    @JsonIgnore
    private String authTag;

    public boolean hasBankPin() {
        return bankPin != null && !bankPin.isBlank();
    }
}
