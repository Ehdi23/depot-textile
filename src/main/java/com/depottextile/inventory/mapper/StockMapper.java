package com.depottextile.inventory.mapper;

import com.depottextile.inventory.dto.StockLevelResponse;
import com.depottextile.inventory.dto.StockMovementResponse;
import com.depottextile.inventory.entity.StockLevel;
import com.depottextile.inventory.entity.StockMovement;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface StockMapper {

    StockLevelResponse toResponse(StockLevel level);

    StockMovementResponse toResponse(StockMovement movement);
}
