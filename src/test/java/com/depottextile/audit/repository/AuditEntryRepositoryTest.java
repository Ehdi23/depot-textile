package com.depottextile.audit.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.depottextile.audit.entity.AuditEntry;
import jakarta.persistence.Column;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class AuditEntryRepositoryTest {

    @Test
    void aJournalLineCanOnlyBeAddedAndRead() {
        assertThat(AuditEntryRepository.class.getMethods()).extracting(Method::getName)
                .containsExactlyInAnyOrder("save", "findAll");
    }

    @Test
    void aJournalLineHasNoSetterAndNoColumnThatAcceptsAnUpdate() {
        assertThat(AuditEntry.class.getMethods()).extracting(Method::getName)
                .noneMatch(name -> name.startsWith("set"));
        assertThat(Arrays.stream(AuditEntry.class.getDeclaredFields())
                .filter(field -> !Modifier.isStatic(field.getModifiers()) && !"id".equals(field.getName())))
                .hasSize(9)
                .allSatisfy(field -> {
                    assertThat(field.getAnnotation(Column.class)).as(field.getName()).isNotNull();
                    assertThat(field.getAnnotation(Column.class).updatable()).as(field.getName()).isFalse();
                });
        assertThat(AuditEntry.class.getDeclaredFields()).extracting(Field::getName)
                .contains("occurredAt", "action", "userId", "oldValue", "newValue", "reason");
    }
}
