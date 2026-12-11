package com.depottextile.store.dto;

import com.depottextile.shared.Texts;
import com.depottextile.store.util.Codes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StoreRequest(
        @NotBlank @Size(max = 20) String code,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 300) String address,
        @Size(max = 30) String phone,
        @Size(max = 500) String receiptHeader,
        @Size(max = 500) String receiptFooter,
        Boolean active) {

    public StoreRequest {
        code = Codes.normalize(code);
        name = Texts.trimToNull(name);
        address = Texts.trimToNull(address);
        phone = Texts.trimToNull(phone);
        receiptHeader = Texts.trimToNull(receiptHeader);
        receiptFooter = Texts.trimToNull(receiptFooter);
        active = active == null || active;
    }
}
