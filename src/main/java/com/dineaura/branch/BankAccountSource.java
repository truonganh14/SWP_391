package com.dineaura.branch;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Source of the branch's effective payment bank account.")
public enum BankAccountSource {
    CUSTOM,
    INHERITED,
    NONE
}
