package com.depottextile.identity;

/**
 * Roles of the application. Each role includes everything the previous one can do:
 * an administrator is also a manager, and a manager is also a cashier.
 */
public enum Role {

    /** Sells, takes payments, prints receipts, opens and closes their own register. */
    CASHIER,

    /** Also manages products and stock, cancels or refunds a sale, reads reports. */
    MANAGER,

    /** Also creates users, changes store settings, backs up and restores data. */
    ADMIN;

    /** Name of the token claim that carries the roles of the user. */
    public static final String CLAIM = "roles";

    /** Authority name as Spring Security expects it, for example {@code ROLE_MANAGER}. */
    public String authority() {
        return "ROLE_" + name();
    }
}
