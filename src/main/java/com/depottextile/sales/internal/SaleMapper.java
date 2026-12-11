package com.depottextile.sales.internal;

import com.depottextile.store.RegisterInfo;
import java.util.Set;
import java.util.UUID;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
interface SaleMapper {

    SaleResponse toResponse(Sale sale, @Context Set<UUID> variantsShortOfStock);

    @Mapping(target = "insufficientStock", expression = "java(variantsShortOfStock.contains(line.getVariantId()))")
    SaleLineResponse toResponse(SaleLine line, @Context Set<UUID> variantsShortOfStock);

    HeldSaleResponse toHeld(Sale sale);

    ReceiptLineResponse toReceiptLine(SaleLine line);

    @Mapping(target = "saleNumber", source = "sale.number")
    @Mapping(target = "completedAt", source = "sale.completedAt")
    @Mapping(target = "storeName", source = "register.store.name")
    @Mapping(target = "storeAddress", source = "register.store.address")
    @Mapping(target = "storePhone", source = "register.store.phone")
    @Mapping(target = "receiptHeader", source = "register.store.receiptHeader")
    @Mapping(target = "receiptFooter", source = "register.store.receiptFooter")
    @Mapping(target = "registerCode", source = "register.code")
    @Mapping(target = "cashierName", source = "cashierName")
    @Mapping(target = "lines", source = "sale.lines")
    @Mapping(target = "total", source = "sale.total")
    @Mapping(target = "cashReceived", source = "sale.cashReceived")
    @Mapping(target = "cardAmount", source = "sale.cardAmount")
    @Mapping(target = "changeGiven", source = "sale.changeGiven")
    @Mapping(target = "paymentMode", source = "sale.paymentMode")
    ReceiptResponse toReceipt(Sale sale, RegisterInfo register, String cashierName);
}
