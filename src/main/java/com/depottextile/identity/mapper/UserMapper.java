package com.depottextile.identity.mapper;

import com.depottextile.identity.dto.UserResponse;
import com.depottextile.identity.entity.AppUser;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(target = "hasPin", expression = "java(user.getPinHash() != null)")
    UserResponse toResponse(AppUser user);
}
