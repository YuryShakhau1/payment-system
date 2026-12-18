package by.shakhau.ps.auth.messaging.mapper;

import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
import by.shakhau.ps.core.messaging.event.UserUpdatedEvent;
import by.shakhau.ps.core.service.model.UserInfo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserEventMapper {

    @Mapping(source = "tempPassword", target = "password")
    UserInfo toUserInfo(UserCreatedEvent event);

    @Mapping(source = "role", target = "role")
    UserCreatedEvent toUserCreatedEvent(UserInfo event, String role);

    UserInfo toUserInfo(UserUpdatedEvent event);
}
