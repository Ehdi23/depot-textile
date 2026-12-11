package com.depottextile.identity.internal;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
interface UserMapper {

    @Mapping(target = "hasPin", expression = "java(user.getPinHash() != null)")
    UserResponse toResponse(AppUser user);
}
