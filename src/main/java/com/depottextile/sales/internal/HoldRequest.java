package com.depottextile.sales.internal;

import com.depottextile.shared.Texts;
import jakarta.validation.constraints.Size;

record HoldRequest(@Size(max = 100) String label) {

    HoldRequest {
        label = Texts.trimToNull(label);
    }
}
