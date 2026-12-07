package com.dineaura.restaurant;

import com.dineaura.common.BankAccount;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DefaultBankAccount extends BankAccount {
    @JsonIgnore
    private Integer cassoEncryptionVersion;
}
