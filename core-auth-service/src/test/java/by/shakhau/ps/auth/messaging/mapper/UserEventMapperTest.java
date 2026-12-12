package by.shakhau.ps.auth.messaging.mapper;

import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
import by.shakhau.ps.core.messaging.event.UserUpdatedEvent;
import by.shakhau.ps.core.service.model.UserInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserEventMapperTest {

    private final UserEventMapper mapper = Mappers.getMapper(UserEventMapper.class);

    @Test
    @DisplayName("Событие создания пользователя: маппит временный пароль в поле password")
    void toUserInfo_whenCreatedEvent_shouldMapTempPasswordToPassword() {
        // given
        UUID userId = UUID.randomUUID();
        LocalDate birthDate = LocalDate.of(1990, 5, 20);
        UserCreatedEvent event = new UserCreatedEvent(
                userId, "John", "Doe", "john@test.com", birthDate, new StringBuilder("TempPass1!"), "ROLE_USER");

        // when
        UserInfo userInfo = mapper.toUserInfo(event);

        // then
        assertThat(userInfo.getUserId()).isEqualTo(userId);
        assertThat(userInfo.getFirstName()).isEqualTo("John");
        assertThat(userInfo.getLastName()).isEqualTo("Doe");
        assertThat(userInfo.getEmail()).isEqualTo("john@test.com");
        assertThat(userInfo.getBirthDate()).isEqualTo(birthDate);
        assertThat(userInfo.getPassword()).hasToString("TempPass1!");
    }

    @Test
    @DisplayName("Событие обновления пользователя: маппит основные поля и статус активности")
    void toUserInfo_whenUpdatedEvent_shouldMapFieldsAndActiveStatus() {
        // given
        UUID userId = UUID.randomUUID();
        UserUpdatedEvent event = new UserUpdatedEvent(userId, "Jane", "Smith", "jane@test.com", false);

        // when
        UserInfo userInfo = mapper.toUserInfo(event);

        // then
        assertThat(userInfo.getUserId()).isEqualTo(userId);
        assertThat(userInfo.getFirstName()).isEqualTo("Jane");
        assertThat(userInfo.getLastName()).isEqualTo("Smith");
        assertThat(userInfo.getEmail()).isEqualTo("jane@test.com");
        assertThat(userInfo.getActive()).isFalse();
        assertThat(userInfo.getPassword()).isNull();
    }

    @Test
    @DisplayName("Событие создания пользователя: маппит роль из аргумента метода")
    void toUserCreatedEvent_whenUserInfoProvided_shouldMapRoleFromArgument() {
        // given
        UUID userId = UUID.randomUUID();
        LocalDate birthDate = LocalDate.of(1985, 1, 10);
        UserInfo userInfo = new UserInfo();
        userInfo.setUserId(userId);
        userInfo.setFirstName("John");
        userInfo.setLastName("Doe");
        userInfo.setEmail("john@test.com");
        userInfo.setBirthDate(birthDate);
        userInfo.setPassword(new StringBuilder("TempPass1!"));

        // when
        UserCreatedEvent event = mapper.toUserCreatedEvent(userInfo, "ROLE_ADMIN");

        // then
        assertThat(event.getUserId()).isEqualTo(userId);
        assertThat(event.getFirstName()).isEqualTo("John");
        assertThat(event.getLastName()).isEqualTo("Doe");
        assertThat(event.getEmail()).isEqualTo("john@test.com");
        assertThat(event.getBirthDate()).isEqualTo(birthDate);
        assertThat(event.getRole()).isEqualTo("ROLE_ADMIN");
        assertThat(event.getTempPassword()).isNull();
    }

    @Test
    @DisplayName("Событие создания пользователя: возвращает null при null-событии")
    void toUserInfo_whenCreatedEventIsNull_shouldReturnNull() {
        // when
        UserInfo userInfo = mapper.toUserInfo((UserCreatedEvent) null);

        // then
        assertThat(userInfo).isNull();
    }
}
