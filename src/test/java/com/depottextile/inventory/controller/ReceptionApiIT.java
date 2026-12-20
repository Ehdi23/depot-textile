package com.depottextile.inventory.controller;

import static com.depottextile.inventory.controller.ReceptionCalls.CASHIER;
import static com.depottextile.inventory.controller.ReceptionCalls.MANAGER;
import static com.depottextile.inventory.controller.ReceptionCalls.invoiceLine;
import static com.depottextile.inventory.controller.ReceptionCalls.scanBody;
import static com.depottextile.testsupport.ShopFixture.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.depottextile.testsupport.ShopFixture;
import jakarta.persistence.EntityManager;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ReceptionApiIT {

    private static final String NOT_DRAFT =
            "Cette réception n'est plus un brouillon : elle ne peut plus être modifiée.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private ReceptionCalls calls;
    private UUID algiers;
    private UUID oran;
    private UUID zara;
    private UUID mango;
    private UUID shirts;
    private UUID trousers;

    @BeforeEach
    void openAShop() throws Exception {
        ShopFixture shop = new ShopFixture(mockMvc);
        calls = new ReceptionCalls(mockMvc);
        algiers = shop.store("ALG1");
        oran = shop.store("ORN1");
        zara = calls.brand("Zara");
        mango = calls.brand("Mango");
        shirts = calls.category("Chemises");
        trousers = calls.category("Pantalons");
    }

    @Test
    void aCashierOpensADraftWithoutLines() throws Exception {
        UUID requestId = UUID.randomUUID();
        calls.create(CASHIER, requestId, algiers, "  Arrivage du 12  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.storeId").value(algiers.toString()))
                .andExpect(jsonPath("$.label").value("Arrivage du 12"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.invoiced").value(false))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.validatedAt").doesNotExist())
                .andExpect(jsonPath("$.lines").value(empty()));

        assertThat(read("select user_id from reception where request_id = ?", UUID.class, requestId))
                .isEqualTo(ShopFixture.USER_ID);
    }

    @Test
    void refusesACreationThatLacksAFieldOrNamesNoStore() throws Exception {
        calls.create(CASHIER, null, algiers, "Arrivage").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.requestId").isNotEmpty());
        calls.create(CASHIER, UUID.randomUUID(), null, "Arrivage").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.storeId").isNotEmpty());
        calls.create(CASHIER, UUID.randomUUID(), algiers, "   ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.label").isNotEmpty());
        calls.create(CASHIER, UUID.randomUUID(), algiers, "x".repeat(101)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.label").isNotEmpty());
        calls.create(CASHIER, UUID.randomUUID(), UUID.randomUUID(), "Arrivage")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La boutique indiquée n'existe pas."));
        assertThat(count("reception")).isZero();

        calls.create(CASHIER, UUID.randomUUID(), algiers, "x".repeat(100)).andExpect(status().isCreated());
    }

    @Test
    void theSameCreationSentTwiceAnswersWithTheFirstReception() throws Exception {
        UUID requestId = UUID.randomUUID();
        String first = calls.create(CASHIER, requestId, algiers, "Arrivage").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = calls.create(CASHIER, requestId, algiers, "Arrivage").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first);
        assertThat(count("reception")).isEqualTo(1);
        assertThat(count("audit_entry where action = 'RECEPTION_CREATED'")).isEqualTo(1);
    }

    @Test
    void aRequestIdThatServedForAnotherReceptionIsRefused() throws Exception {
        UUID requestId = UUID.randomUUID();
        calls.create(CASHIER, requestId, algiers, "Arrivage").andExpect(status().isCreated());

        calls.create(CASHIER, requestId, oran, "Arrivage").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette demande a déjà servi pour une autre réception."));
        calls.create(CASHIER, requestId, algiers, "Autre arrivage").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette demande a déjà servi pour une autre réception."));
        assertThat(count("reception")).isEqualTo(1);
    }

    @Test
    void aReceptionNeedsACallerWhoIsAtLeastCashier() throws Exception {
        String body = "{\"requestId\": \"%s\", \"storeId\": \"%s\", \"label\": \"Arrivage\"}"
                .formatted(UUID.randomUUID(), algiers);
        mockMvc.perform(post("/api/receptions").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        calls.send("VISITOR", post("/api/receptions"), body).andExpect(status().isForbidden());
        UUID id = calls.created(algiers, "Arrivage");
        calls.read("VISITOR", id).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/receptions").with(role("VISITOR"))).andExpect(status().isForbidden());
        calls.scan("VISITOR", id, scanBody(UUID.randomUUID(), "900001", zara, null, 12))
                .andExpect(status().isForbidden());
        UUID line = calls.lineId(calls.scan(id, "900001", zara, null), 0);
        calls.cartons("VISITOR", id, line, "{\"count\": 3, \"piecesPerCarton\": 12}")
                .andExpect(status().isForbidden());
        calls.removeLine("VISITOR", id, line).andExpect(status().isForbidden());
        calls.read(CASHIER, id).andExpect(status().isOk()).andExpect(jsonPath("$.lines[0].cartons.count").value(1));
    }

    @Test
    void listsTheReceptionsNewestFirstWithTheirLinesAndAnnouncedPieces() throws Exception {
        UUID old = calls.created(algiers, "Ancien");
        UUID recent = calls.created(algiers, "Récent");
        UUID elsewhere = calls.created(oran, "Oran");
        calls.invoice(MANAGER, recent, invoiceLine("T-SHIRTS", zara, null, 48, "850.00")).andExpect(status().isOk());
        calls.scan(recent, "900001", mango, null).andExpect(status().isOk());
        calls.scan(recent, "900001", mango, null).andExpect(status().isOk());
        calls.cancel(MANAGER, elsewhere).andExpect(status().isOk());
        entityManager.flush();
        jdbc.update("update reception set created_at = timestamp with time zone '2001-01-01 10:00:00+00' "
                + "where id = ?", old);
        jdbc.update("update reception set created_at = timestamp with time zone '2002-01-03 10:00:00+00' "
                + "where id = ?", elsewhere);
        entityManager.clear();

        mockMvc.perform(get("/api/receptions").with(role(CASHIER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].label").value(contains("Récent", "Oran", "Ancien")))
                .andExpect(jsonPath("$.content[0].id").value(recent.toString()))
                .andExpect(jsonPath("$.content[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.content[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$.content[0].lineCount").value(2))
                .andExpect(jsonPath("$.content[0].announcedQuantity").value(72))
                .andExpect(jsonPath("$.content[1].status").value("CANCELLED"))
                .andExpect(jsonPath("$.content[2].lineCount").value(0))
                .andExpect(jsonPath("$.content[2].announcedQuantity").value(0))
                .andExpect(jsonPath("$.content[0].lines").doesNotExist());
        mockMvc.perform(get("/api/receptions").param("sort", "label,asc").with(role(CASHIER)))
                .andExpect(jsonPath("$.content[*].label").value(contains("Récent", "Oran", "Ancien")));
        mockMvc.perform(get("/api/receptions").param("storeId", algiers.toString()).with(role(CASHIER)))
                .andExpect(jsonPath("$.content[*].label").value(contains("Récent", "Ancien")));
        mockMvc.perform(get("/api/receptions").param("status", "CANCELLED").with(role(CASHIER)))
                .andExpect(jsonPath("$.content[*].label").value(contains("Oran")));
        mockMvc.perform(get("/api/receptions").param("storeId", algiers.toString()).param("status", "CANCELLED")
                        .with(role(CASHIER)))
                .andExpect(jsonPath("$.content").value(empty()));
        mockMvc.perform(get("/api/receptions").param("size", "1").param("page", "1").with(role(CASHIER)))
                .andExpect(jsonPath("$.page.totalPages").value(3))
                .andExpect(jsonPath("$.content[*].label").value(contains("Oran")));
        mockMvc.perform(get("/api/receptions").param("status", "LOST").with(role(CASHIER)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anUnknownReceptionIsNotFoundWhateverIsAsked() throws Exception {
        UUID unknown = UUID.randomUUID();
        String missing = "Réception introuvable.";
        calls.read(CASHIER, unknown).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(missing));
        calls.invoice(MANAGER, unknown).andExpect(status().isNotFound());
        calls.scan(unknown, "900001", zara, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(missing));
        calls.cartons(unknown, UUID.randomUUID(), 1, 1).andExpect(status().isNotFound());
        calls.removeLine(CASHIER, unknown, UUID.randomUUID()).andExpect(status().isNotFound());
        calls.sort(unknown, UUID.randomUUID(), null).andExpect(status().isNotFound());
        calls.validate(MANAGER, unknown).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(missing));
        calls.cancel(MANAGER, unknown).andExpect(status().isNotFound());
    }

    @Test
    void aManagerEntersTheInvoiceAndReplacesIt() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        calls.scan(id, "900009", mango, null).andExpect(status().isOk());

        calls.invoice(MANAGER, id, invoiceLine(" T-SHIRTS ZARA ", zara, null, 48, "850.0"),
                        invoiceLine("PANTALONS", zara, trousers, 1, 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiced").value(true))
                .andExpect(jsonPath("$.lines.length()").value(3))
                .andExpect(jsonPath("$.lines[0].invoiceLabel").doesNotExist())
                .andExpect(jsonPath("$.lines[0].expectedQuantity").doesNotExist())
                .andExpect(jsonPath("$.lines[1].id").isNotEmpty())
                .andExpect(jsonPath("$.lines[1].brand.id").value(zara.toString()))
                .andExpect(jsonPath("$.lines[1].brand.name").value("Zara"))
                .andExpect(jsonPath("$.lines[1].category").doesNotExist())
                .andExpect(jsonPath("$.lines[1].invoiceLabel").value("T-SHIRTS ZARA"))
                .andExpect(jsonPath("$.lines[1].expectedQuantity").value(48))
                .andExpect(jsonPath("$.lines[1].purchasePrice").value(850.00))
                .andExpect(jsonPath("$.lines[1].cartons.count").value(0))
                .andExpect(jsonPath("$.lines[1].cartons.piecesPerCarton").value(0))
                .andExpect(jsonPath("$.lines[1].cartonCodes").value(empty()))
                .andExpect(jsonPath("$.lines[1].countedQuantity").doesNotExist())
                .andExpect(jsonPath("$.lines[1].quantities.announced").value(48))
                .andExpect(jsonPath("$.lines[1].quantities.real").value(48))
                .andExpect(jsonPath("$.lines[1].quantities.gap").value(0))
                .andExpect(jsonPath("$.lines[1].quantities.sorted").value(0))
                .andExpect(jsonPath("$.lines[1].parts").value(empty()))
                .andExpect(jsonPath("$.lines[2].category.id").value(trousers.toString()))
                .andExpect(jsonPath("$.lines[2].category.name").value("Pantalons"))
                .andExpect(jsonPath("$.lines[2].expectedQuantity").value(1))
                .andExpect(jsonPath("$.lines[2].purchasePrice").value(0.0));
        assertThat(calls.read(MANAGER, id).andReturn().getResponse().getContentAsString())
                .contains("\"purchasePrice\":850.00");

        calls.invoice(MANAGER, id, invoiceLine("VESTES", mango, shirts, 10, "3200.50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiced").value(true))
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].cartonCodes").value(contains("900009")))
                .andExpect(jsonPath("$.lines[1].invoiceLabel").value("VESTES"))
                .andExpect(jsonPath("$.lines[1].purchasePrice").value(3200.50));
        assertThat(count("audit_entry where action = 'RECEPTION_INVOICE_REPLACED' and old_value = '2' "
                + "and new_value = '1'")).isEqualTo(1);
        calls.invoice(MANAGER, id).andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiced").value(false))
                .andExpect(jsonPath("$.lines.length()").value(1));
        assertThat(count("reception_line")).isEqualTo(1);
    }

    @Test
    void refusesToReplaceAnInvoiceWhoseLinesAlreadyHaveCartonsOrASorting() throws Exception {
        String inUse = "Une ligne de facture a déjà des cartons ou un tri : retirez-les avant de remplacer la facture.";
        UUID id = calls.created(algiers, "Arrivage");
        calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 24, "850.00"),
                invoiceLine("VESTES", mango, null, 10, "3200.00")).andExpect(status().isOk());
        UUID vests = calls.lineId(calls.scan(id, "900001", mango, null), 1);

        calls.invoice(MANAGER, id).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(inUse));
        calls.read(MANAGER, id).andExpect(jsonPath("$.lines.length()").value(2));

        calls.cartons(id, vests, 0, 12).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[1].cartonCodes").value(empty()));
        calls.sort(id, vests, null, ReceptionCalls.newArticle("Veste", "M", null, "6000.00", 4))
                .andExpect(status().isOk());
        calls.invoice(MANAGER, id).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(inUse));

        calls.sort(id, vests, null).andExpect(status().isOk());
        calls.invoice(MANAGER, id, invoiceLine("VESTES", mango, null, 12, "3000.00")).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].expectedQuantity").value(12));
    }

    @Test
    void refusesAnInvoiceLineThatIsIncompleteOrOutOfBounds() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 0, "850.00")),
                "lines[0].quantity");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 1_000_001, "850.00")),
                "lines[0].quantity");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, "null", "850.00")),
                "lines[0].quantity");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 5, "-0.01")),
                "lines[0].purchasePrice");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 5, "8.505")),
                "lines[0].purchasePrice");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 5, "null")),
                "lines[0].purchasePrice");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", null, null, 5, "850.00")),
                "lines[0].brandId");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("  ", zara, null, 5, "850.00")), "lines[0].label");
        expectInvalid(calls.invoice(MANAGER, id, invoiceLine("x".repeat(201), zara, null, 5, "850.00")),
                "lines[0].label");
        String[] tooMany = new String[201];
        Arrays.fill(tooMany, invoiceLine("T-SHIRTS", zara, null, 5, "850.00"));
        expectInvalid(calls.invoice(MANAGER, id, tooMany), "lines");
        expectInvalid(calls.send(MANAGER, put("/api/receptions/{id}/invoice", id), "{}"), "lines");
        calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", UUID.randomUUID(), null, 5, "850.00"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La marque indiquée n'existe pas."));
        calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, UUID.randomUUID(), 5, "850.00"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La catégorie indiquée n'existe pas."));
        assertThat(count("reception_line")).isZero();

        calls.invoice(MANAGER, id, invoiceLine("x".repeat(200), zara, null, 1_000_000, "850.00"))
                .andExpect(status().isOk());
    }

    @Test
    void theInvoiceTheSortingTheValidationAndTheCancellationNeedAManager() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        UUID line = calls.lineId(calls.scan(id, "900001", zara, null), 0);

        calls.invoice(CASHIER, id, invoiceLine("T-SHIRTS", zara, null, 24, "850.00"))
                .andExpect(status().isForbidden());
        calls.sorting(CASHIER, id, line, ReceptionCalls.sortingBody(null, 0)).andExpect(status().isForbidden());
        calls.validate(CASHIER, id).andExpect(status().isForbidden());
        calls.cancel(CASHIER, id).andExpect(status().isForbidden());

        calls.read(CASHIER, id).andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.invoiced").value(false))
                .andExpect(jsonPath("$.lines[0].countedQuantity").doesNotExist());
        calls.cancel("ADMIN", id).andExpect(status().isOk());
    }

    @Test
    void aScannedCartonOpensALineAndTheSameCodeAddsACartonToIt() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");

        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), " 900001 ", zara, shirts, 12))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiced").value(false))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].brand.name").value("Zara"))
                .andExpect(jsonPath("$.lines[0].category.name").value("Chemises"))
                .andExpect(jsonPath("$.lines[0].invoiceLabel").doesNotExist())
                .andExpect(jsonPath("$.lines[0].expectedQuantity").doesNotExist())
                .andExpect(jsonPath("$.lines[0].purchasePrice").doesNotExist())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(1))
                .andExpect(jsonPath("$.lines[0].cartons.piecesPerCarton").value(12))
                .andExpect(jsonPath("$.lines[0].cartonCodes").value(contains("900001")))
                .andExpect(jsonPath("$.lines[0].quantities.announced").value(12))
                .andExpect(jsonPath("$.lines[0].quantities.real").value(12))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(0));

        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "900001", UUID.randomUUID(), UUID.randomUUID(), 99))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].brand.name").value("Zara"))
                .andExpect(jsonPath("$.lines[0].cartons.count").value(2))
                .andExpect(jsonPath("$.lines[0].cartons.piecesPerCarton").value(12))
                .andExpect(jsonPath("$.lines[0].cartonCodes").value(contains("900001")))
                .andExpect(jsonPath("$.lines[0].quantities.announced").value(24));

        calls.scan(id, "900002", zara, shirts).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[1].cartonCodes").value(contains("900002")))
                .andExpect(jsonPath("$.lines[1].cartons.count").value(1));
        assertThat(count("reception_scan")).isEqualTo(3);
    }

    @Test
    void aScannedCartonGoesToTheFirstInvoiceLineOfItsBrandWhoseCategoryAgrees() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        calls.invoice(MANAGER, id, invoiceLine("PANTALONS", zara, trousers, 30, "1500.00"),
                invoiceLine("DIVERS", zara, null, 48, "850.00"),
                invoiceLine("AUTRES", zara, null, 10, "100.00")).andExpect(status().isOk());

        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "A", zara, shirts, 12)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(3))
                .andExpect(jsonPath("$.lines[0].cartons.count").value(0))
                .andExpect(jsonPath("$.lines[1].cartons.count").value(1))
                .andExpect(jsonPath("$.lines[1].cartons.piecesPerCarton").value(12))
                .andExpect(jsonPath("$.lines[1].cartonCodes").value(contains("A")))
                .andExpect(jsonPath("$.lines[1].category.name").value("Chemises"))
                .andExpect(jsonPath("$.lines[1].quantities.announced").value(48))
                .andExpect(jsonPath("$.lines[1].quantities.real").value(12))
                .andExpect(jsonPath("$.lines[1].quantities.gap").value(-36))
                .andExpect(jsonPath("$.lines[2].cartons.count").value(0));
        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "B", zara, null, 6)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(1))
                .andExpect(jsonPath("$.lines[0].cartons.piecesPerCarton").value(6))
                .andExpect(jsonPath("$.lines[0].category.name").value("Pantalons"));
        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "C", zara, shirts, 20)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[1].cartons.count").value(2))
                .andExpect(jsonPath("$.lines[1].cartons.piecesPerCarton").value(12))
                .andExpect(jsonPath("$.lines[1].cartonCodes").value(contains("A", "C")))
                .andExpect(jsonPath("$.lines[1].quantities.real").value(24));
        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "D", zara, trousers, 5)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(2))
                .andExpect(jsonPath("$.lines[2].cartons.count").value(0));
        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "E", mango, null, 5)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(4))
                .andExpect(jsonPath("$.lines[3].brand.name").value("Mango"))
                .andExpect(jsonPath("$.lines[3].expectedQuantity").doesNotExist())
                .andExpect(jsonPath("$.lines[3].cartons.piecesPerCarton").value(5));
    }

    @Test
    void aCartonWhoseCategoryNoInvoiceLineAcceptsOpensItsOwnLine() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        calls.invoice(MANAGER, id, invoiceLine("PANTALONS", zara, trousers, 30, "1500.00"))
                .andExpect(status().isOk());

        calls.scan(id, "A", zara, shirts).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].cartons.count").value(0))
                .andExpect(jsonPath("$.lines[1].category.name").value("Chemises"))
                .andExpect(jsonPath("$.lines[1].expectedQuantity").doesNotExist());
    }

    @Test
    void theSameScanSentTwiceCountsOneCarton() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        UUID other = calls.created(algiers, "Autre");
        String scan = scanBody(UUID.randomUUID(), "900001", zara, null, 12);

        calls.scan(CASHIER, id, scan).andExpect(status().isOk());
        calls.scan(CASHIER, id, scan).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].cartons.count").value(1));
        calls.scan(CASHIER, other, scan).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ce scan a déjà servi pour une autre réception."));

        calls.read(CASHIER, other).andExpect(jsonPath("$.lines").value(empty()));
        assertThat(count("reception_scan")).isEqualTo(1);
        assertThat(read("select carton_count from reception_line", Integer.class)).isEqualTo(1);
    }

    @Test
    void refusesAScanThatIsIncompleteOutOfBoundsOrNamesNoBrand() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        expectInvalid(calls.scan(CASHIER, id, scanBody(null, "900001", zara, null, 12)), "requestId");
        expectInvalid(calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "  ", zara, null, 12)), "code");
        expectInvalid(calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "9".repeat(101), zara, null, 12)), "code");
        expectInvalid(calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "900001", null, null, 12)), "brandId");
        expectInvalid(calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "900001", zara, null, 0)),
                "piecesPerCarton");
        expectInvalid(calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "900001", zara, null, 1001)),
                "piecesPerCarton");
        expectInvalid(calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "900001", zara, null, "null")),
                "piecesPerCarton");
        calls.scan(id, "900001", UUID.randomUUID(), null).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La marque indiquée n'existe pas."));
        calls.scan(id, "900001", zara, UUID.randomUUID()).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("La catégorie indiquée n'existe pas."));
        assertThat(count("reception_line")).isZero();
        assertThat(count("reception_scan")).isZero();

        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "9".repeat(100), zara, null, 1000))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lines[0].cartons.piecesPerCarton").value(1000));
        calls.scan(CASHIER, id, scanBody(UUID.randomUUID(), "900002", zara, null, 1)).andExpect(status().isOk());
    }

    @Test
    void aReceptionAndALineHaveALimitOfLinesAndCartons() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        UUID line = calls.lineId(calls.scan(id, "900001", zara, null), 0);
        calls.cartons(id, line, 1000, 12).andExpect(status().isOk());
        calls.scan(id, "900001", zara, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une ligne ne peut pas dépasser 1000 cartons."));
        calls.cartons(id, line, 999, 12).andExpect(status().isOk());
        calls.scan(id, "900001", zara, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(1000));

        entityManager.flush();
        for (int number = 2; number < 500; number++) {
            jdbc.update("insert into reception_line (id, reception_id, line_no, brand_id, carton_count, "
                    + "pieces_per_carton) values (?, ?, ?, ?, 1, 1)", UUID.randomUUID(), id, number, zara);
        }
        entityManager.clear();
        calls.scan(id, "900500", zara, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(500));
        calls.scan(id, "900501", zara, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une réception ne peut pas dépasser 500 lignes."));
        calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 5, "850.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une réception ne peut pas dépasser 500 lignes."));
        assertThat(count("reception_line")).isEqualTo(500);
    }

    @Test
    void aCashierCorrectsTheCartonsOfALine() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 48, "850.00")).andExpect(status().isOk());
        UUID invoiced = calls.lineId(calls.scan(id, "900001", zara, null), 0);
        UUID scanned = calls.lineId(calls.scan(id, "900002", mango, null), 1);

        calls.cartons(id, invoiced, 5, 10).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(5))
                .andExpect(jsonPath("$.lines[0].cartons.piecesPerCarton").value(10))
                .andExpect(jsonPath("$.lines[0].cartonCodes").value(contains("900001")))
                .andExpect(jsonPath("$.lines[0].quantities.announced").value(48))
                .andExpect(jsonPath("$.lines[0].quantities.real").value(50))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(2));
        calls.cartons(id, scanned, 3, 20).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[1].quantities.announced").value(60))
                .andExpect(jsonPath("$.lines[1].quantities.real").value(60));
        calls.cartons(id, invoiced, 0, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(0))
                .andExpect(jsonPath("$.lines[0].cartonCodes").value(empty()))
                .andExpect(jsonPath("$.lines[0].quantities.real").value(48))
                .andExpect(jsonPath("$.lines[0].quantities.gap").value(0));
        assertThat(count("reception_carton")).isEqualTo(1);

        calls.cartons(id, scanned, 0, 20).andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail")
                .value("Une ligne hors facture garde au moins un carton : supprimez la ligne pour la retirer."));
        calls.cartons(id, scanned, 1, 20).andExpect(status().isOk());
        expectInvalid(calls.cartons(id, scanned, -1, 20), "count");
        expectInvalid(calls.cartons(id, scanned, 1001, 20), "count");
        expectInvalid(calls.cartons(id, scanned, 1, 0), "piecesPerCarton");
        expectInvalid(calls.cartons(id, scanned, 1, 1001), "piecesPerCarton");
        expectInvalid(calls.cartons(CASHIER, id, scanned, "{}"), "count");
        calls.cartons(id, scanned, 1000, 1000).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[1].quantities.real").value(1_000_000));
    }

    @Test
    void aLineIsOnlyReachedThroughItsOwnReception() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        UUID other = calls.created(algiers, "Autre");
        UUID line = calls.lineId(calls.scan(id, "900001", zara, null), 0);
        String missing = "Ligne de réception introuvable.";

        calls.cartons(other, line, 3, 12).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(missing));
        calls.removeLine(MANAGER, other, line).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(missing));
        calls.sort(other, line, 0).andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value(missing));
        calls.cartons(id, UUID.randomUUID(), 3, 12).andExpect(status().isNotFound());

        calls.read(CASHIER, id).andExpect(jsonPath("$.lines[0].cartons.count").value(1));
    }

    @Test
    void aCashierRemovesAScannedLineAndOnlyAManagerAnInvoiceLine() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 48, "850.00")).andExpect(status().isOk());
        String scan = scanBody(UUID.randomUUID(), "900002", mango, null, 12);
        UUID invoiced = calls.lineId(calls.scan(id, "900001", zara, null), 0);
        UUID scanned = calls.lineId(calls.scan(CASHIER, id, scan), 1);

        calls.removeLine(CASHIER, id, invoiced).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Vous n'avez pas les droits pour cette action."));
        calls.removeLine(CASHIER, id, scanned).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].id").value(invoiced.toString()));
        calls.scan(CASHIER, id, scan).andExpect(status().isOk()).andExpect(jsonPath("$.lines.length()").value(1));
        calls.removeLine(CASHIER, id, scanned).andExpect(status().isNotFound());
        calls.removeLine(MANAGER, id, invoiced).andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiced").value(false))
                .andExpect(jsonPath("$.lines").value(empty()));

        assertThat(count("reception_line")).isZero();
        assertThat(count("reception_carton")).isZero();
        calls.scan(id, "900001", zara, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(1));
    }

    @Test
    void onlyAManagerSeesThePurchasePrices() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        calls.invoice(MANAGER, id, invoiceLine("T-SHIRTS", zara, null, 24, "850.00"),
                invoiceLine("VESTES", mango, null, 2, "3200.00")).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].purchasePrice").value(850.00));
        UUID shirtsLine = calls.lineId(calls.read(MANAGER, id), 0);
        UUID vests = calls.lineId(calls.read(MANAGER, id), 1);
        calls.sort(id, shirtsLine, null, ReceptionCalls.newArticle("Polo", "M", "Bleu", "2000.00", 10))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].parts[0].purchasePrice").value(850.00))
                .andExpect(jsonPath("$.lines[0].parts[0].salePrice").value(2000.00));

        expectNoPurchasePrice(calls.read(CASHIER, id));
        expectNoPurchasePrice(calls.scan(id, "900001", zara, null));
        expectNoPurchasePrice(calls.cartons(id, shirtsLine, 2, 12));
        UUID scanned = calls.lineId(calls.scan(id, "900002", calls.brand("Kiabi"), shirts), 2);
        expectNoPurchasePrice(calls.removeLine(CASHIER, id, scanned));
        calls.read("ADMIN", id).andExpect(jsonPath("$.lines[0].purchasePrice").value(850.00))
                .andExpect(jsonPath("$.lines[0].parts[0].purchasePrice").value(850.00));
        calls.removeLine(MANAGER, id, vests).andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].purchasePrice").value(850.00));
    }

    @Test
    void aManagerCancelsADraftOnce() throws Exception {
        UUID id = calls.created(algiers, "Arrivage");
        UUID line = calls.lineId(calls.scan(id, "900001", zara, null), 0);

        calls.cancel(MANAGER, id).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.validatedAt").doesNotExist())
                .andExpect(jsonPath("$.lines[0].cartons.count").value(1));
        calls.cancel(MANAGER, id).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(NOT_DRAFT));

        expectEveryChangeRefused(id, line);
        calls.read(CASHIER, id).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].cartons.count").value(1))
                .andExpect(jsonPath("$.lines[0].cartons.piecesPerCarton").value(12))
                .andExpect(jsonPath("$.lines[0].countedQuantity").doesNotExist());
        assertThat(count("stock_movement")).isZero();
        assertThat(count("product")).isZero();
    }

    private void expectEveryChangeRefused(UUID id, UUID line) throws Exception {
        calls.invoice(MANAGER, id).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.scan(id, "900777", zara, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.cartons(id, line, 4, 6).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.sort(id, line, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.removeLine(MANAGER, id, line).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
        calls.validate(MANAGER, id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(NOT_DRAFT));
    }

    private static void expectNoPurchasePrice(ResultActions answer) throws Exception {
        String body = answer.andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].purchasePrice").doesNotExist())
                .andExpect(jsonPath("$.lines[0].expectedQuantity").value(24))
                .andExpect(jsonPath("$.lines[0].parts[0].purchasePrice").doesNotExist())
                .andExpect(jsonPath("$.lines[0].parts[0].salePrice").value(2000.00))
                .andExpect(jsonPath("$.lines[1].purchasePrice").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("\"purchasePrice\":8").doesNotContain("\"purchasePrice\":3");
    }

    private static void expectInvalid(ResultActions answer, String field) throws Exception {
        answer.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['" + field + "']").isNotEmpty());
    }

    private int count(String tableAndCondition) {
        return read("select count(*) from " + tableAndCondition, Integer.class);
    }

    private <T> T read(String sql, Class<T> type, Object... arguments) {
        entityManager.flush();
        return jdbc.queryForObject(sql, type, arguments);
    }
}
