package com.depottextile.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceptionCarton {

    @Column(name = "reception_id", nullable = false, updatable = false)
    private UUID receptionId;

    @Column(nullable = false, updatable = false, length = 100)
    private String code;

    ReceptionCarton(UUID receptionId, String code) {
        this.receptionId = receptionId;
        this.code = code;
    }
}
