package com.depottextile.inventory.mapper;

import com.depottextile.inventory.dto.StockLevelResponse;
import com.depottextile.inventory.dto.StockMovementResponse;
import com.depottextile.inventory.dto.StockSplitPartResponse;
import com.depottextile.inventory.dto.StockSplitResponse;
import com.depottextile.inventory.entity.StockLevel;
import com.depottextile.inventory.entity.StockMovement;
import com.depottextile.inventory.entity.StockSplit;
import com.depottextile.inventory.entity.StockSplitPart;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface StockMapper {

    StockLevelResponse toResponse(StockLevel level);

    StockMovementResponse toResponse(StockMovement movement);

    StockSplitResponse toResponse(StockSplit split);

    StockSplitPartResponse toResponse(StockSplitPart part);
}
