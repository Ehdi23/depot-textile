package com.depottextile.identity;

/** Each role includes everything the previous one can do. */
public enum Role {

    CASHIER,

    MANAGER,

    ADMIN;

    public static final String CLAIM = "roles";

    public String authority() {
        return "ROLE_" + name();
    }
}
