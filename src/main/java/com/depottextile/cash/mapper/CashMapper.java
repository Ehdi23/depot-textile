package com.depottextile.cash.mapper;

import com.depottextile.cash.dto.CashMovementResponse;
import com.depottextile.cash.dto.CashSessionResponse;
import com.depottextile.cash.entity.CashMovement;
import com.depottextile.cash.entity.CashSession;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface CashMapper {

    CashSessionResponse toResponse(CashSession session);

    CashMovementResponse toResponse(CashMovement movement);
}
