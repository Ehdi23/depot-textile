package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.cashier;
import static com.depottextile.catalog.controller.CatalogApiTestSupport.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.repository.BrandRepository;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ProductSearchApiIT {

    private static final String REFERENCES = "$.content[*].reference";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository products;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private BrandRepository brands;

    @Autowired
    private EntityManager entityManager;

    private Category tShirts;
    private Category trousers;
    private Brand atlas;
    private Brand sahara;

    @BeforeEach
    void fillCatalog() {
        tShirts = categories.saveAndFlush(new Category("T-shirts"));
        trousers = categories.saveAndFlush(new Category("Pantalons"));
        atlas = brands.saveAndFlush(new Brand("Atlas"));
        sahara = brands.saveAndFlush(new Brand("Sahara"));

        Product cotton = product("TS-001", "T-shirt coton", tShirts, atlas, true);
        cotton.addVariant("SKU-COTON-M", "M", null).setBarcode("6130000000017");
        cotton.addVariant("SKU-COTON-L", "L", null).setBarcode("6130000000024");
        cotton.getVariants().get(0).setActive(false);
        products.saveAndFlush(cotton);

        Product canvas = product("PA-001", "Pantalon toile", trousers, atlas, true);
        canvas.addVariant("SKU-PANT-40", "40", null).setBarcode("6130000000031");
        products.saveAndFlush(canvas);

        Product linen = product("TS-002", "T-shirt lin", tShirts, sahara, false);
        linen.addVariant("SKU-LIN-M", "M", null);
        products.saveAndFlush(linen);

        products.saveAndFlush(product("JE-TS9", "Jean brut", null, null, true));
    }

    @Test
    void listsEveryProductWithoutFilter() throws Exception {
        search().andExpect(jsonPath(REFERENCES, contains("JE-TS9", "PA-001", "TS-001", "TS-002")));
    }

    @Test
    void findsTextInTheNameWhateverTheCase() throws Exception {
        search("q", "SHIRT").andExpect(jsonPath(REFERENCES, contains("TS-001", "TS-002")));
        search("q", "pantalon T").andExpect(jsonPath(REFERENCES, contains("PA-001")));
    }

    @Test
    void findsTextInTheReferenceWhateverTheCase() throws Exception {
        search("q", "e-ts").andExpect(jsonPath(REFERENCES, contains("JE-TS9")));
        search("q", "TS-00").andExpect(jsonPath(REFERENCES, contains("TS-001", "TS-002")));
    }

    @Test
    void findsTheProductThatOwnsTheExactBarcodeOrSku() throws Exception {
        search("q", "6130000000024").andExpect(jsonPath(REFERENCES, contains("TS-001")))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        search("q", "SKU-PANT-40").andExpect(jsonPath(REFERENCES, contains("PA-001")));
        search("q", "SKU-COTON-M").andExpect(jsonPath(REFERENCES, contains("TS-001")));
    }

    @Test
    void doesNotMatchPartOfABarcodeOrOfASku() throws Exception {
        search("q", "613000000002").andExpect(jsonPath("$.page.totalElements").value(0));
        search("q", "130000000024").andExpect(jsonPath("$.page.totalElements").value(0));
        search("q", "SKU-PANT").andExpect(jsonPath("$.page.totalElements").value(0));
        search("q", "sku-pant-40").andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void ignoresBlankTextAndTrimsIt() throws Exception {
        search("q", "   ").andExpect(jsonPath("$.page.totalElements").value(4));
        search("q", "").andExpect(jsonPath("$.page.totalElements").value(4));
        search("q", "  shirt ").andExpect(jsonPath(REFERENCES, contains("TS-001", "TS-002")));
        search("q", " 6130000000031 ").andExpect(jsonPath(REFERENCES, contains("PA-001")));
    }

    @Test
    void readsWildcardCharactersAsPlainText() throws Exception {
        products.saveAndFlush(product("PR-100", "Remise 100% coton_bio \\ lin", null, null, true));

        search("q", "%").andExpect(jsonPath(REFERENCES, contains("PR-100")));
        search("q", "_").andExpect(jsonPath(REFERENCES, contains("PR-100")));
        search("q", "\\").andExpect(jsonPath(REFERENCES, contains("PR-100")));
        search("q", "t_shirt").andExpect(jsonPath("$.page.totalElements").value(0));
        search("q", "T%coton").andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void filtersByCategory() throws Exception {
        search("categoryId", tShirts.getId().toString())
                .andExpect(jsonPath(REFERENCES, contains("TS-001", "TS-002")));
        search("categoryId", trousers.getId().toString()).andExpect(jsonPath(REFERENCES, contains("PA-001")));
    }

    @Test
    void filtersByBrand() throws Exception {
        search("brandId", atlas.getId().toString()).andExpect(jsonPath(REFERENCES, contains("PA-001", "TS-001")));
        search("brandId", sahara.getId().toString()).andExpect(jsonPath(REFERENCES, contains("TS-002")));
    }

    @Test
    void filtersByActivity() throws Exception {
        search("active", "true").andExpect(jsonPath(REFERENCES, contains("JE-TS9", "PA-001", "TS-001")));
        search("active", "false").andExpect(jsonPath(REFERENCES, contains("TS-002")));
    }

    @Test
    void combinesTheFiltersSoThatAProductMustPassEachOfThem() throws Exception {
        search("q", "shirt", "active", "true").andExpect(jsonPath(REFERENCES, contains("TS-001")));
        search("q", "shirt", "brandId", sahara.getId().toString())
                .andExpect(jsonPath(REFERENCES, contains("TS-002")));
        search("categoryId", tShirts.getId().toString(), "brandId", atlas.getId().toString())
                .andExpect(jsonPath(REFERENCES, contains("TS-001")));
        search("brandId", atlas.getId().toString(), "active", "false")
                .andExpect(jsonPath("$.page.totalElements").value(0));
        search("q", "6130000000031", "categoryId", tShirts.getId().toString())
                .andExpect(jsonPath("$.page.totalElements").value(0));
        search("q", "t", "categoryId", tShirts.getId().toString(), "brandId", atlas.getId().toString(),
                "active", "true").andExpect(jsonPath(REFERENCES, contains("TS-001")));
    }

    @Test
    void keepsPaginationAndTheSortByReferenceOnAFilteredList() throws Exception {
        search("q", "shirt", "size", "1")
                .andExpect(jsonPath(REFERENCES, contains("TS-001")))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.page.totalPages").value(2));
        search("q", "shirt", "size", "1", "page", "1").andExpect(jsonPath(REFERENCES, contains("TS-002")));
        search("q", "shirt", "sort", "reference,desc").andExpect(jsonPath(REFERENCES, contains("TS-002", "TS-001")));
    }

    @Test
    void summaryCarriesTheAlertThresholdAndTheNumberOfVariantsActiveOrNot() throws Exception {
        search().andExpect(jsonPath("$.content[2].reference").value("TS-001"))
                .andExpect(jsonPath("$.content[2].alertThreshold").value(3))
                .andExpect(jsonPath("$.content[2].variantCount").value(2))
                .andExpect(jsonPath("$.content[2].categoryName").value("T-shirts"))
                .andExpect(jsonPath("$.content[2].brandName").value("Atlas"))
                .andExpect(jsonPath("$.content[1].variantCount").value(1))
                .andExpect(jsonPath("$.content[0].reference").value("JE-TS9"))
                .andExpect(jsonPath("$.content[0].variantCount").value(0))
                .andExpect(jsonPath("$.content[0].variants").doesNotExist());
    }

    @Test
    void readsAPageInAFixedNumberOfQueriesWhateverTheNumberOfProducts() throws Exception {
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        entityManager.clear();
        statistics.clear();

        search("q", "t").andExpect(jsonPath("$.page.totalElements").value(4))
                .andExpect(jsonPath("$.content[2].categoryName").value("T-shirts"));

        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(3);
        statistics.setStatisticsEnabled(false);
    }

    @Test
    void refusesAFilterThatIsNotAnIdentifierOrNotABoolean() throws Exception {
        mockMvc.perform(get("/api/products").param("categoryId", "abc").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.categoryId").isNotEmpty());
        mockMvc.perform(get("/api/products").param("active", "perhaps").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.active").isNotEmpty());
    }

    @Test
    void cashierCannotSearchProducts() throws Exception {
        mockMvc.perform(get("/api/products").param("q", "shirt").param("active", "true").with(cashier()))
                .andExpect(status().isForbidden());
    }

    private ResultActions search(String... namesAndValues) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/products").with(manager());
        for (int index = 0; index < namesAndValues.length; index += 2) {
            request.param(namesAndValues[index], namesAndValues[index + 1]);
        }
        return mockMvc.perform(request).andExpect(status().isOk());
    }

    private static Product product(String reference, String name, Category category, Brand brand, boolean active) {
        Product product = new Product(reference, name, new BigDecimal("800.00"), new BigDecimal("1500.00"));
        product.setCategory(category);
        product.setBrand(brand);
        product.setAlertThreshold(3);
        product.setActive(active);
        return product;
    }
}
