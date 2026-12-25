package com.dineaura.common;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BankAccount {
    private String bankPin;
    private String bankName;
    private String accountName;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String accountNumber;

    @JsonIgnore
    private String cassoSecretToken;

    @JsonIgnore
    private String iv;

    @JsonIgnore
    private String authTag;

    @JsonIgnore
    private Integer cassoEncryptionVersion;

    // Kiểm tra tài khoản ngân hàng đã có mã BIN VietQR hay chưa
    public boolean hasBankPin() {
        return bankPin != null && !bankPin.isBlank();
    }
}
