package com.depottextile.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

/** The single row that says the first administrator exists: its key refuses a second setup. */
@Entity
@Table(name = "installation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Installation implements Persistable<Integer> {

    private static final int THE_ONLY_ONE = 1;

    @Id
    private Integer id;

    @Column(name = "set_up_at", nullable = false)
    private Instant setUpAt;

    public Installation(Instant setUpAt) {
        this.id = THE_ONLY_ONE;
        this.setUpAt = setUpAt;
    }

    /** Always inserted, never merged: a second insert must fail on the key instead of updating the row. */
    @Override
    @Transient
    public boolean isNew() {
        return true;
    }
}
