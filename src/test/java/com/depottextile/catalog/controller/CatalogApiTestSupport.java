package com.depottextile.catalog.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

final class CatalogApiTestSupport {

    private CatalogApiTestSupport() {
    }

    static RequestPostProcessor manager() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER"));
    }

    static RequestPostProcessor cashier() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CASHIER"));
    }
}
