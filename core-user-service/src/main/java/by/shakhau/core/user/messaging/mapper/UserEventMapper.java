package by.shakhau.core.user.messaging.mapper;

import by.shakhau.core.user.repository.entity.UserEntity;
import by.shakhau.core.user.service.model.User;
import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
import by.shakhau.ps.core.messaging.event.UserUpdatedEvent;
import by.shakhau.ps.core.service.model.UserInfo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserEventMapper {

    @Mapping(source = "id", target = "userId")
    UserCreatedEvent toUserCreatedEvent(User user);

    @Mapping(source = "user.userId", target = "id")
    @Mapping(source = "active", target = "active")
    User toUser(UserCreatedEvent user, boolean active);

    @Mapping(source = "name", target = "firstName")
    @Mapping(source = "surname", target = "lastName")
    @Mapping(source = "id", target = "userId")
    UserUpdatedEvent toUserUpdatedEvent(UserEntity user);
}
