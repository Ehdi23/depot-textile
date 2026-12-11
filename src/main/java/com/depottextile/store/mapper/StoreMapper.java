package com.depottextile.store.mapper;

import com.depottextile.store.RegisterInfo;
import com.depottextile.store.StoreInfo;
import com.depottextile.store.dto.RegisterResponse;
import com.depottextile.store.dto.StoreResponse;
import com.depottextile.store.entity.CashRegister;
import com.depottextile.store.entity.Store;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface StoreMapper {

    StoreResponse toResponse(Store store);

    @Mapping(target = "storeId", source = "store.id")
    RegisterResponse toResponse(CashRegister register);

    StoreInfo toInfo(Store store);

    RegisterInfo toInfo(CashRegister register);
}
