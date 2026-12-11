package com.depottextile.store.internal;

import com.depottextile.store.RegisterInfo;
import com.depottextile.store.StoreInfo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
interface StoreMapper {

    StoreResponse toResponse(Store store);

    @Mapping(target = "storeId", source = "store.id")
    RegisterResponse toResponse(CashRegister register);

    StoreInfo toInfo(Store store);

    RegisterInfo toInfo(CashRegister register);
}
