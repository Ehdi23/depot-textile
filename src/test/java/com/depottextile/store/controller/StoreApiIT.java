package com.depottextile.store.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.store.RegisterInfo;
import com.depottextile.store.StoreDirectory;
import com.depottextile.store.entity.CashRegister;
import com.depottextile.store.entity.Store;
import com.depottextile.store.repository.CashRegisterRepository;
import com.depottextile.store.repository.StoreRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class StoreApiIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StoreRepository stores;

    @Autowired
    private CashRegisterRepository registers;

    @Autowired
    private StoreDirectory directory;

    @Test
    void administratorCreatesStoreThatCashiersCanList() throws Exception {
        mockMvc.perform(post("/api/stores").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \" alg1 \", \"name\": \"Alger centre\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.code").value("ALG1"))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/stores").with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Alger centre"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void onlyAdministratorChangesStoresAndRegisters() throws Exception {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));

        mockMvc.perform(post("/api/stores").with(role("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"ORN1\", \"name\": \"Oran\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/stores/{id}/registers", store.getId()).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"C1\", \"name\": \"Caisse 1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/stores")).andExpect(status().isUnauthorized());
    }

    @Test
    void managerCannotUpdateStore() throws Exception {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));

        mockMvc.perform(put("/api/stores/{id}", store.getId()).with(role("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"ORN1\", \"name\": \"Oran\", \"active\": false}"))
                .andExpect(status().isForbidden());

        Store unchanged = stores.findById(store.getId()).orElseThrow();
        assertThat(unchanged.getCode()).isEqualTo("ALG1");
        assertThat(unchanged.getName()).isEqualTo("Alger centre");
        assertThat(unchanged.isActive()).isTrue();
    }

    @Test
    void managerCannotUpdateRegister() throws Exception {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));
        CashRegister register = registers.saveAndFlush(new CashRegister(store, "C1", "Caisse 1"));

        mockMvc.perform(put("/api/stores/{id}/registers/{registerId}", store.getId(), register.getId())
                        .with(role("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"C9\", \"name\": \"Caisse entrée\", \"active\": false}"))
                .andExpect(status().isForbidden());

        CashRegister unchanged = registers.findById(register.getId()).orElseThrow();
        assertThat(unchanged.getCode()).isEqualTo("C1");
        assertThat(unchanged.getName()).isEqualTo("Caisse 1");
        assertThat(unchanged.isActive()).isTrue();
    }

    @Test
    void refusesToGiveStoreOrRegisterTheCodeOfAnother() throws Exception {
        Store algiers = stores.saveAndFlush(new Store("ALG1", "Alger centre"));
        stores.saveAndFlush(new Store("ORN1", "Oran"));
        registers.saveAndFlush(new CashRegister(algiers, "C1", "Caisse 1"));
        CashRegister second = registers.saveAndFlush(new CashRegister(algiers, "C2", "Caisse 2"));

        mockMvc.perform(put("/api/stores/{id}", algiers.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"orn1\", \"name\": \"Alger\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une boutique porte déjà le code « ORN1 »."));
        mockMvc.perform(put("/api/stores/{id}/registers/{registerId}", algiers.getId(), second.getId())
                        .with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"C1\", \"name\": \"Caisse 2\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette boutique a déjà une caisse « C1 »."));

        assertThat(algiers.getCode()).isEqualTo("ALG1");
        assertThat(second.getCode()).isEqualTo("C2");
    }

    @Test
    void rejectsStoreCodeAlreadyUsedAndMissingName() throws Exception {
        stores.saveAndFlush(new Store("ALG1", "Alger centre"));

        mockMvc.perform(post("/api/stores").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"alg1\", \"name\": \"Autre\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une boutique porte déjà le code « ALG1 »."));
        mockMvc.perform(post("/api/stores").with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"ORN1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").isNotEmpty());
    }

    @Test
    void updatesSettingsAndReceiptTemplateOfStore() throws Exception {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));

        mockMvc.perform(put("/api/stores/{id}", store.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"code": "ALG1", "name": "Alger Didouche", "address": "12 rue Didouche",
                                 "phone": "021 00 00 00", "receiptHeader": "Merci de votre visite",
                                 "receiptFooter": "Ni repris ni échangé sans ticket", "active": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alger Didouche"))
                .andExpect(jsonPath("$.receiptHeader").value("Merci de votre visite"))
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/stores/{id}", store.getId()).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address").value("12 rue Didouche"));
        mockMvc.perform(get("/api/stores/{id}", UUID.randomUUID()).with(role("CASHIER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Boutique introuvable."));
    }

    @Test
    void createsListsAndUpdatesRegistersOfStore() throws Exception {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));

        mockMvc.perform(post("/api/stores/{id}/registers", store.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"c1\", \"name\": \"Caisse 1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("C1"))
                .andExpect(jsonPath("$.storeId").value(store.getId().toString()))
                .andExpect(jsonPath("$.active").value(true));
        UUID registerId = registers.findAll().get(0).getId();

        mockMvc.perform(put("/api/stores/{id}/registers/{registerId}", store.getId(), registerId)
                        .with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"C1\", \"name\": \"Caisse entrée\", \"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Caisse entrée"))
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/stores/{id}/registers", store.getId()).with(role("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Caisse entrée"));
        mockMvc.perform(put("/api/stores/{id}/registers/{registerId}", store.getId(), UUID.randomUUID())
                        .with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"C9\", \"name\": \"X\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Caisse introuvable."));
    }

    @Test
    void registerCodeIsUniqueInsideItsStoreOnly() throws Exception {
        Store algiers = stores.saveAndFlush(new Store("ALG1", "Alger centre"));
        Store oran = stores.saveAndFlush(new Store("ORN1", "Oran"));
        registers.saveAndFlush(new CashRegister(algiers, "C1", "Caisse 1"));

        mockMvc.perform(post("/api/stores/{id}/registers", algiers.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"C1\", \"name\": \"Bis\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette boutique a déjà une caisse « C1 »."));
        mockMvc.perform(post("/api/stores/{id}/registers", oran.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"C1\", \"name\": \"Caisse 1\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void directoryGivesRegisterWithItsStoreToOtherModules() {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));
        CashRegister register = registers.saveAndFlush(new CashRegister(store, "C1", "Caisse 1"));

        RegisterInfo found = directory.findRegister(register.getId()).orElseThrow();

        assertThat(found.code()).isEqualTo("C1");
        assertThat(found.active()).isTrue();
        assertThat(found.store().id()).isEqualTo(store.getId());
        assertThat(found.store().name()).isEqualTo("Alger centre");
        assertThat(directory.findStore(store.getId())).isPresent();
        assertThat(directory.findRegister(UUID.randomUUID())).isEmpty();
    }

    @Test
    void createsARegisterThatIsNotYetInService() throws Exception {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));

        mockMvc.perform(post("/api/stores/{id}/registers", store.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"C1\", \"name\": \"Caisse 1\", \"active\": false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(false));

        assertThat(registers.findAll()).singleElement().satisfies(
                register -> assertThat(register.isActive()).isFalse());
    }

    @Test
    void changesTheCodeOfAStoreAndOfARegister() throws Exception {
        Store store = stores.saveAndFlush(new Store("ALG1", "Alger centre"));
        CashRegister register = registers.saveAndFlush(new CashRegister(store, "C1", "Caisse 1"));

        mockMvc.perform(put("/api/stores/{id}", store.getId()).with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"alg2\", \"name\": \"Alger\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ALG2"));
        mockMvc.perform(put("/api/stores/{id}/registers/{registerId}", store.getId(), register.getId())
                        .with(role("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"c9\", \"name\": \"Caisse 1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("C9"));

        assertThat(store.getCode()).isEqualTo("ALG2");
        assertThat(register.getCode()).isEqualTo("C9");
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
