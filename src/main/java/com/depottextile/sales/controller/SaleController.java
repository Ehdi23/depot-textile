package com.depottextile.sales.controller;

import com.depottextile.sales.dto.HeldSaleResponse;
import com.depottextile.sales.dto.HoldRequest;
import com.depottextile.sales.dto.LineRequest;
import com.depottextile.sales.dto.OpenSaleRequest;
import com.depottextile.sales.dto.PaymentRequest;
import com.depottextile.sales.dto.QuantityRequest;
import com.depottextile.sales.dto.ReceiptResponse;
import com.depottextile.sales.dto.ResumeRequest;
import com.depottextile.sales.dto.SaleResponse;
import com.depottextile.sales.service.SaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sales")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CASHIER')")
@Tag(name = "Sale", description = "Sales at the register: cart, held sales, payment and receipt data")
public class SaleController {

    private final SaleService service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Start a sale on a register; the sale belongs to the store of that register",
            description = "Sent again before an article is in the sale, it answers with the same sale: a "
                    + "lost answer or a second click never leaves an empty sale behind.")
    public SaleResponse open(@Valid @RequestBody OpenSaleRequest request) {
        return service.open(request);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read a sale with its lines")
    public SaleResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/held")
    @Operation(summary = "List the held sales of a store, or of one of its registers, oldest first, by page",
            description = "The order is fixed: a sort parameter is ignored.")
    public PagedModel<HeldSaleResponse> held(
            @RequestParam UUID storeId, @RequestParam(required = false) UUID registerId,
            @ParameterObject Pageable pageable) {
        return new PagedModel<>(service.held(storeId, registerId, pageable));
    }

    @PostMapping("/{id}/lines")
    @Operation(summary = "Add a scanned article to the sale",
            description = "The scanned text is a QR identifier, a barcode or a SKU. The price is read from "
                    + "the catalog. Scanning an article already in the sale increases its quantity. An article "
                    + "without enough stock in the store is refused. requestId is a UUID chosen by the "
                    + "caller: the same scan sent again answers with the sale and adds nothing more.")
    public SaleResponse addLine(@PathVariable UUID id, @Valid @RequestBody LineRequest request) {
        return service.addLine(id, request);
    }

    @PutMapping("/{id}/lines/{lineId}")
    @Operation(summary = "Change the quantity of a line")
    public SaleResponse changeQuantity(
            @PathVariable UUID id, @PathVariable UUID lineId, @Valid @RequestBody QuantityRequest request) {
        return service.changeQuantity(id, lineId, request);
    }

    @DeleteMapping("/{id}/lines/{lineId}")
    @Operation(summary = "Remove a line from the sale")
    public SaleResponse removeLine(@PathVariable UUID id, @PathVariable UUID lineId) {
        return service.removeLine(id, lineId);
    }

    @PostMapping("/{id}/hold")
    @Operation(summary = "Put the sale on hold, with an optional label, to serve another customer",
            description = "Refused once the register is closed. A register with a held sale cannot be "
                    + "closed. Sent again, it is refused with 409 and the first label is kept.")
    public SaleResponse hold(@PathVariable UUID id, @Valid @RequestBody(required = false) HoldRequest request) {
        return service.hold(id, request);
    }

    @PostMapping("/{id}/resume")
    @Operation(summary = "Resume a held sale on the register that held it",
            description = "Another register is refused with 409: the cash would land in the wrong drawer. "
                    + "Sent again, it is refused with 409 and changes nothing.")
    public SaleResponse resume(@PathVariable UUID id, @Valid @RequestBody ResumeRequest request) {
        return service.resume(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Abandon a sale that was not paid; the stock is untouched")
    public SaleResponse abandon(@PathVariable UUID id) {
        return service.abandon(id);
    }

    @PostMapping("/{id}/payment")
    @Operation(summary = "Pay and validate the sale: cash, card, or both",
            description = "Change is what the cash and card amounts exceed the total by. The stock of the "
                    + "store drops in the same transaction; the payment is refused when the stock no "
                    + "longer covers a line.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409",
            description = "The amounts do not cover the total, or the stock no longer covers a line")
    public SaleResponse pay(@PathVariable UUID id, @Valid @RequestBody PaymentRequest request) {
        return service.pay(id, request);
    }

    @GetMapping("/{id}/receipt")
    @Operation(summary = "Data of the receipt of a validated sale, with the receipt template of the store")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "The sale is not validated yet")
    public ReceiptResponse receipt(@PathVariable UUID id) {
        return service.receipt(id);
    }
}
