package com.depottextile.catalog.controller;


import com.depottextile.testsupport.ShopFixture;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

final class CatalogApiTestSupport {

    private CatalogApiTestSupport() {
    }

    static RequestPostProcessor manager() {
        return ShopFixture.role("MANAGER");
    }

    static RequestPostProcessor cashier() {
        return ShopFixture.role("CASHIER");
    }
}
