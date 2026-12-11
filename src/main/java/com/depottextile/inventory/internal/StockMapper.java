package com.depottextile.inventory.internal;

import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
interface StockMapper {

    StockLevelResponse toResponse(StockLevel level);

    StockMovementResponse toResponse(StockMovement movement);
}
