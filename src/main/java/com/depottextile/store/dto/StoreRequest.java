package com.depottextile.store.dto;

import com.depottextile.shared.Texts;
import com.depottextile.store.util.Codes;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(example = "{\"code\": \"ORN1\", \"name\": \"Oran centre\", \"address\": \"4 rue Larbi Ben M'hidi, "
        + "Oran\", \"phone\": \"041 00 00 00\", \"receiptHeader\": \"Bienvenue\", "
        + "\"receiptFooter\": \"Merci de votre visite\", \"active\": true}")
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
