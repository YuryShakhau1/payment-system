package by.shakhau.ps.auth.mapper;

import by.shakhau.ps.auth.controller.dto.response.UserResponse;
import by.shakhau.ps.auth.model.UserCredential;
import by.shakhau.ps.core.service.model.UserInfo;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserCredentialMapperTest {

    private final UserCredentialMapper mapper = Mappers.getMapper(UserCredentialMapper.class);

    @Test
    void toUserCredential_whenUserInfoProvided_shouldMapFieldsAndActiveStatus() {
        // given
        UUID userId = UUID.randomUUID();
        UserInfo userInfo = userInfo(userId);

        // when
        UserCredential credential = mapper.toUserCredential(true, userInfo);

        // then
        assertThat(credential.getUserId()).isEqualTo(userId);
        assertThat(credential.getFirstName()).isEqualTo("John");
        assertThat(credential.getLastName()).isEqualTo("Doe");
        assertThat(credential.getEmail()).isEqualTo("john@test.com");
        assertThat(credential.getPasswordActive()).isFalse();
        assertThat(credential.getActive()).isTrue();
    }

    @Test
    void toUserCredential_whenUserInfoIsNull_shouldFillOnlyActiveStatus() {
        // when
        UserCredential credential = mapper.toUserCredential(false, null);

        // then
        assertThat(credential).isNotNull();
        assertThat(credential.getActive()).isFalse();
        assertThat(credential.getUserId()).isNull();
        assertThat(credential.getEmail()).isNull();
    }

    @Test
    void toUserCredential_whenAllArgumentsNull_shouldReturnNull() {
        // when
        UserCredential credential = mapper.toUserCredential(null, null);

        // then
        assertThat(credential).isNull();
    }

    @Test
    void toGetUserResponse_whenCredentialProvided_shouldMapPersonalFieldsAndActiveStatus() {
        // given
        UserCredential credential = credential(UUID.randomUUID());

        // when
        UserResponse response = mapper.toGetUserResponse(credential);

        // then
        assertThat(response.firstName()).isEqualTo("John");
        assertThat(response.lastName()).isEqualTo("Doe");
        assertThat(response.email()).isEqualTo("john@test.com");
        assertThat(response.active()).isTrue();
    }

    @Test
    void toGetUserResponse_whenCredentialIsNull_shouldReturnNull() {
        // when
        UserResponse response = mapper.toGetUserResponse(null);

        // then
        assertThat(response).isNull();
    }

    @Test
    void updateUserCredential_whenSomeFieldsNull_shouldUpdateOnlyProvidedFields() {
        // given
        UserCredential credential = credential(UUID.randomUUID());
        UserInfo userInfo = new UserInfo();
        userInfo.setFirstName("Jane");
        userInfo.setPasswordActive(false);

        // when
        mapper.updateUserCredential(userInfo, credential);

        // then
        assertThat(credential.getFirstName()).isEqualTo("Jane");
        assertThat(credential.getLastName()).isEqualTo("Doe");
        assertThat(credential.getEmail()).isEqualTo("john@test.com");
    }

    @Test
    void updateUserCredential_whenPasswordFieldsProvided_shouldKeepPasswordState() {
        // given
        UserCredential credential = credential(UUID.randomUUID());
        UserInfo userInfo = userInfo(UUID.randomUUID());
        userInfo.setPasswordActive(false);
        userInfo.setPassword(new StringBuilder("NewPass1!"));

        // when
        mapper.updateUserCredential(userInfo, credential);

        // then
        assertThat(credential.getPasswordActive()).isTrue();
        assertThat(credential.getPasswordHash()).isEqualTo("password-hash");
    }

    @Test
    void updateUserCredential_whenUserInfoIsNull_shouldDoNothing() {
        // given
        UserCredential credential = credential(UUID.randomUUID());

        // when
        mapper.updateUserCredential(null, credential);

        // then
        assertThat(credential.getFirstName()).isEqualTo("John");
        assertThat(credential.getPasswordActive()).isTrue();
    }

    private UserInfo userInfo(UUID userId) {
        UserInfo userInfo = new UserInfo();
        userInfo.setUserId(userId);
        userInfo.setFirstName("John");
        userInfo.setLastName("Doe");
        userInfo.setEmail("john@test.com");
        userInfo.setPasswordActive(false);
        return userInfo;
    }

    private UserCredential credential(UUID userId) {
        UserCredential credential = new UserCredential();
        credential.setUserId(userId);
        credential.setFirstName("John");
        credential.setLastName("Doe");
        credential.setEmail("john@test.com");
        credential.setPasswordHash("password-hash");
        credential.setPasswordActive(true);
        credential.setActive(true);
        return credential;
    }
}
