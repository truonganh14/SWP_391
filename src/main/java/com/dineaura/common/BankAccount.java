package com.dineaura.common;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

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
}
