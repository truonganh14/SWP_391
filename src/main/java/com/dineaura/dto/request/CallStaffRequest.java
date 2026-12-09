package com.dineaura.dto.request;

import com.dineaura.model.enums.CallStaffType;
import jakarta.validation.constraints.Size;

/** Ca body deu tuy chon: khong gui requestType thi tinh la GENERAL_ASSISTANCE. */
public record CallStaffRequest(CallStaffType requestType, @Size(max = 200) String note) {
}
