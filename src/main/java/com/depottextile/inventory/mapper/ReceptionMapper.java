package com.depottextile.inventory.mapper;

import com.depottextile.inventory.dto.CartonsResponse;
import com.depottextile.inventory.dto.QuantitiesResponse;
import com.depottextile.inventory.dto.ReceptionLineResponse;
import com.depottextile.inventory.dto.ReceptionPartResponse;
import com.depottextile.inventory.dto.ReceptionResponse;
import com.depottextile.inventory.dto.ReceptionSummaryResponse;
import com.depottextile.inventory.entity.Reception;
import com.depottextile.inventory.entity.ReceptionLine;
import com.depottextile.inventory.entity.ReceptionPart;
import com.depottextile.inventory.repository.ReceptionTotals;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ReceptionMapper {

    ReceptionResponse toResponse(Reception reception, @Context ReceptionLabels labels);

    @Mapping(target = "brand", expression = "java(labels.brand(line.getBrandId()))")
    @Mapping(target = "category", expression = "java(labels.category(line.getCategoryId()))")
    @Mapping(target = "purchasePrice", expression = "java(labels.purchasePrice(line.getPurchasePrice()))")
    @Mapping(target = "cartons", source = "line")
    @Mapping(target = "quantities", source = "line")
    ReceptionLineResponse toResponse(ReceptionLine line, @Context ReceptionLabels labels);

    @Mapping(target = "productName", expression = "java(labels.productName(part))")
    @Mapping(target = "purchasePrice", expression = "java(labels.purchasePrice(part.getPurchasePrice()))")
    ReceptionPartResponse toResponse(ReceptionPart part, @Context ReceptionLabels labels);

    @Mapping(target = "count", source = "cartonCount")
    CartonsResponse toCartons(ReceptionLine line);

    QuantitiesResponse toQuantities(ReceptionLine line);

    @Mapping(target = "id", source = "reception.id")
    @Mapping(target = "lineCount", source = "totals.lineCount")
    @Mapping(target = "announcedQuantity", source = "totals.announcedQuantity")
    ReceptionSummaryResponse toSummary(Reception reception, ReceptionTotals totals);
}
