package com.depottextile.catalog.controller;

import static com.depottextile.catalog.controller.CatalogApiTestSupport.cashier;
import static com.depottextile.catalog.controller.CatalogApiTestSupport.manager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.repository.BrandRepository;
import com.depottextile.catalog.repository.CategoryRepository;
import com.depottextile.catalog.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class CategoryAndBrandApiIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private BrandRepository brands;

    @Autowired
    private ProductRepository products;

    @ParameterizedTest
    @ValueSource(strings = {"/api/categories", "/api/brands"})
    void managerCreatesAndCashierLists(String path) throws Exception {
        mockMvc.perform(post(path).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"  Atlas  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Atlas"));

        mockMvc.perform(get(path).with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Atlas"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/categories", "/api/brands"})
    void cashierCannotCreate(String path) throws Exception {
        mockMvc.perform(post(path).with(cashier()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Atlas\"}"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/categories", "/api/brands"})
    void rejectsRequestWithoutToken(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/categories", "/api/brands"})
    void rejectsBlankNameWithFrenchMessage(String path) throws Exception {
        mockMvc.perform(post(path).with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La demande contient des champs invalides."))
                .andExpect(jsonPath("$.errors.name").value("ne doit pas être vide"));
    }

    @Test
    void rejectsCategoryNameAlreadyUsedWhateverTheCase() throws Exception {
        categories.saveAndFlush(new Category("T-shirts"));

        mockMvc.perform(post("/api/categories").with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"t-SHIRTS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une catégorie porte déjà le nom « t-SHIRTS »."));
    }

    @Test
    void rejectsBrandNameAlreadyUsedWhateverTheCase() throws Exception {
        brands.saveAndFlush(new Brand("Atlas"));

        mockMvc.perform(post("/api/brands").with(manager()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"ATLAS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une marque porte déjà le nom « ATLAS »."));
    }

    @Test
    void renamesCategory() throws Exception {
        Category category = categories.saveAndFlush(new Category("T-shirts"));

        mockMvc.perform(put("/api/categories/{id}", category.getId()).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Tee-shirts\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tee-shirts"));

        assertThat(categories.findById(category.getId()).orElseThrow().getName()).isEqualTo("Tee-shirts");
    }

    @Test
    void renamesBrand() throws Exception {
        Brand brand = brands.saveAndFlush(new Brand("Atlas"));

        mockMvc.perform(put("/api/brands/{id}", brand.getId()).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Atlas Sport\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Atlas Sport"));
    }

    @Test
    void cashierCannotRenameOrDeleteCategory() throws Exception {
        Category category = categories.saveAndFlush(new Category("T-shirts"));

        mockMvc.perform(put("/api/categories/{id}", category.getId()).with(cashier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Tee-shirts\"}"))
                .andExpect(status().isForbidden());
        assertThat(categories.findById(category.getId()).orElseThrow().getName()).isEqualTo("T-shirts");

        mockMvc.perform(delete("/api/categories/{id}", category.getId()).with(cashier()))
                .andExpect(status().isForbidden());
        assertThat(categories.findById(category.getId())).isPresent();
    }

    @Test
    void cashierCannotRenameOrDeleteBrand() throws Exception {
        Brand brand = brands.saveAndFlush(new Brand("Atlas"));

        mockMvc.perform(put("/api/brands/{id}", brand.getId()).with(cashier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Atlas Sport\"}"))
                .andExpect(status().isForbidden());
        assertThat(brands.findById(brand.getId()).orElseThrow().getName()).isEqualTo("Atlas");

        mockMvc.perform(delete("/api/brands/{id}", brand.getId()).with(cashier()))
                .andExpect(status().isForbidden());
        assertThat(brands.findById(brand.getId())).isPresent();
    }

    @Test
    void refusesToRenameBrandToNameOfAnother() throws Exception {
        brands.saveAndFlush(new Brand("Zara"));
        Brand brand = brands.saveAndFlush(new Brand("Atlas"));

        mockMvc.perform(put("/api/brands/{id}", brand.getId()).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"ZARA\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une marque porte déjà le nom « ZARA »."));
    }

    @Test
    void refusesToRenameCategoryToNameOfAnother() throws Exception {
        categories.saveAndFlush(new Category("Pantalons"));
        Category category = categories.saveAndFlush(new Category("T-shirts"));

        mockMvc.perform(put("/api/categories/{id}", category.getId()).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Pantalons\"}"))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/categories", "/api/brands"})
    void answersNotFoundForUnknownIdentifier(String path) throws Exception {
        mockMvc.perform(put(path + "/{id}", UUID.randomUUID()).with(manager())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"X\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").isNotEmpty());
        mockMvc.perform(delete(path + "/{id}", UUID.randomUUID()).with(manager()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletesUnusedCategoryAndBrand() throws Exception {
        Category category = categories.saveAndFlush(new Category("T-shirts"));
        Brand brand = brands.saveAndFlush(new Brand("Atlas"));

        mockMvc.perform(delete("/api/categories/{id}", category.getId()).with(manager()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/brands/{id}", brand.getId()).with(manager()))
                .andExpect(status().isNoContent());

        assertThat(categories.findById(category.getId())).isEmpty();
        assertThat(brands.findById(brand.getId())).isEmpty();
    }

    @Test
    void refusesToDeleteCategoryOrBrandUsedByProduct() throws Exception {
        Category category = categories.saveAndFlush(new Category("T-shirts"));
        Brand brand = brands.saveAndFlush(new Brand("Atlas"));
        Product product = new Product("TS-100", "T-shirt", new BigDecimal("800.00"), new BigDecimal("1500.00"));
        product.setCategory(category);
        product.setBrand(brand);
        products.saveAndFlush(product);

        mockMvc.perform(delete("/api/categories/{id}", category.getId()).with(manager()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette catégorie est utilisée par des produits."));
        mockMvc.perform(delete("/api/brands/{id}", brand.getId()).with(manager()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette marque est utilisée par des produits."));
    }
}
