package by.shakhau.ps.auth.service.impl;

import by.shakhau.ps.auth.mapper.UserCredentialMapper;
import by.shakhau.ps.auth.messaging.mapper.UserEventMapper;
import by.shakhau.ps.auth.messaging.producer.RegisteredUserCredentialsProducer;
import by.shakhau.ps.auth.model.UserCredential;
import by.shakhau.ps.auth.model.UserShortCredential;
import by.shakhau.ps.auth.repository.UserCredentialRepository;
import by.shakhau.ps.auth.repository.UserShortCredentialRepository;
import by.shakhau.ps.auth.service.UserRoleService;
import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
import by.shakhau.ps.core.service.model.UserInfo;
import by.shakhau.ps.core.service.exception.KafkaConnectionException;
import by.shakhau.ps.core.service.exception.ResourceForbiddenException;
import by.shakhau.ps.core.service.exception.ResourceNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserCredentialServiceImplTest {

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserRoleService userRoleService;

    @Mock
    private UserEventMapper userEventMapper;

    @Mock
    private UserCredentialMapper mapper;

    @Mock
    private UserCredentialRepository repository;

    @Mock
    private UserShortCredentialRepository shortRepository;

    @Mock
    private RegisteredUserCredentialsProducer registeredUserCredentialsProducer;

    @InjectMocks
    private UserCredentialServiceImpl service;

    @Test
    void shouldReturnUserShortCredentialWhenEmailExists() {
        String email = "user@test.com";

        UserShortCredential credential = new UserShortCredential();

        when(shortRepository.findByEmail(email)).thenReturn(Optional.of(credential));

        UserShortCredential result = service.findByEmail(email);

        assertEquals(credential, result);

        verify(shortRepository).findByEmail(email);
    }

    @Test
    void shouldReturnNullEmailDoesNotExist() {
        String email = "unknown@test.com";

        when(shortRepository.findByEmail(email)).thenReturn(Optional.empty());

        UserShortCredential result = service.findByEmail(email);

        assertNull(result);
        verify(shortRepository).findByEmail(email);
    }

    @Test
    void shouldReturnUserCredentialWhenUserExists() {
        UUID userId = UUID.randomUUID();
        UserCredential credential = new UserCredential();

        when(repository.findById(userId)).thenReturn(Optional.of(credential));

        UserCredential result = service.findByUserId(userId);

        assertEquals(credential, result);
        verify(repository).findById(userId);
    }

    @Test
    void shouldThrowExceptionWhenUserDoesNotExist() {
        UUID userId = UUID.randomUUID();

        when(repository.findById(userId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception =
                assertThrows(
                        ResourceNotFoundException.class,
                        () -> service.findByUserId(userId));

        assertEquals("User ID %s not found".formatted(userId), exception.getMessage());
    }

    @Test
    void shouldUpdateExistingCredentialWhenUserFromExternalSystem() {
        UUID userId = UUID.randomUUID();
        UserInfo userInfo = createUserInfo(userId);
        UserCredential newCredential = createCredential();
        UserCredential existingCredential = createCredential();

        when(mapper.toUserCredential(true, userInfo)).thenReturn(newCredential);
        when(passwordEncoder.encode(any(StringBuilder.class))).thenReturn("hash");
        when(repository.existsById(userId)).thenReturn(true);
        when(repository.findById(userId)).thenReturn(Optional.of(existingCredential));

        service.registerUser(userInfo, "ROLE_USER");

        assertFalse(existingCredential.getPasswordActive());
        assertEquals("hash", existingCredential.getPasswordHash());
        verify(repository).save(existingCredential);
        verify(repository, never()).insertIfDoesNotExist(any());
    }

    @Test
    void shouldInsertCredentialWhenExternalUserIdExistsButCredentialDoesNotExist() {
        UUID userId = UUID.randomUUID();
        UserInfo userInfo = createUserInfo(userId);
        UserCredential credential = createCredential();

        when(mapper.toUserCredential(true, userInfo)).thenReturn(credential);
        when(passwordEncoder.encode(any(StringBuilder.class))).thenReturn("hash");
        when(repository.existsById(userId)).thenReturn(false);

        service.registerUser(userInfo, "ROLE_USER");

        assertFalse(credential.getPasswordActive());
        verify(repository).insertIfDoesNotExist(credential);
        verify(repository, never()).save(any());
        verify(userRoleService).addUserRole(userId, "ROLE_USER");
    }

    @Test
    void shouldUpdateExistingCredentialWhenExternalUserAlreadyExists() {
        UUID userId = UUID.randomUUID();
        UserInfo userInfo = createUserInfo(userId);
        UserCredential newCredential = createCredential();
        UserCredential existingCredential = createCredential();

        when(mapper.toUserCredential(true, userInfo)).thenReturn(newCredential);
        when(passwordEncoder.encode(any(StringBuilder.class))).thenReturn("hash");
        when(repository.existsById(userId)).thenReturn(true);
        when(repository.findById(userId)).thenReturn(Optional.of(existingCredential));

        service.registerUser(userInfo, "ROLE_USER");

        assertFalse(existingCredential.getPasswordActive());
        assertEquals("hash", existingCredential.getPasswordHash());
        verify(repository).save(existingCredential);
        verify(repository, never()).insertIfDoesNotExist(any());
        verify(userRoleService).addUserRole(userId, "ROLE_USER");
    }

    @Test
    void shouldThrowExceptionWhenExternalUserDoesNotHaveId() {
        UserInfo userInfo = createUserInfo(null);
        UserCredential credential = createCredential();

        when(mapper.toUserCredential(true, userInfo)).thenReturn(credential);
        when(passwordEncoder.encode(any(StringBuilder.class))).thenReturn("hash");

        ResourceForbiddenException exception = assertThrows(ResourceForbiddenException.class, () ->
                service.registerUser(userInfo, "ROLE_USER"));

        assertEquals("External user must have id", exception.getMessage());
        verifyNoInteractions(repository);
        verifyNoInteractions(userRoleService);
    }

    @Test
    void shouldUpdateUserWhenUserExists() {
        UUID userId = UUID.randomUUID();
        UserInfo userInfo = createUserInfo(userId);
        List<UserInfo> userInfos = List.of(userInfo);
        UserCredential credential = createCredential();

        when(repository.findById(userId)).thenReturn(Optional.of(credential));

        service.update(userInfos);

        verify(mapper).updateUserCredential(userInfo, credential);
        verify(repository).saveAll(List.of(credential));
    }

    @Test
    void shouldThrowExceptionWhenUpdatingUnknownUser() {
        UUID userId = UUID.randomUUID();
        List<UserInfo> userInfos = List.of(createUserInfo(userId));

        when(repository.findById(userId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.update(userInfos));

        verify(repository, never()).save(any());
    }

    @Test
    void shouldUpdatePasswordWhenPasswordIsChanged() {
        UUID userId = UUID.randomUUID();
        StringBuilder password = new StringBuilder("password");

        when(passwordEncoder.encode(any(StringBuilder.class))).thenReturn("hash");

        service.updatePassword(userId, password);

        verify(repository).updatePassword(userId, "hash");
        verify(passwordEncoder).encode(any(StringBuilder.class));
    }

    @Test
    void shouldUpdateActiveWhenActiveStatusChanges() {
        UUID userId = UUID.randomUUID();

        service.updateActive(userId, true);

        verify(repository).updateActive(userId, true);
    }

    @Test
    @DisplayName("Регистрация внешнего пользователя: регистрирует учётные данные и отправляет событие")
    void registerExternalUser_whenUserRegistered_shouldRegisterAndSendEvent() {
        // given
        UUID userId = UUID.randomUUID();
        UserInfo userInfo = createUserInfo(userId);
        UserCredential credential = createCredential();
        UserCreatedEvent createdEvent = new UserCreatedEvent();
        when(mapper.toUserCredential(true, userInfo)).thenReturn(credential);
        when(passwordEncoder.encode(any(StringBuilder.class))).thenReturn("hash");
        when(repository.existsById(userId)).thenReturn(false);
        when(userEventMapper.toUserCreatedEvent(userInfo, "ROLE_USER")).thenReturn(createdEvent);

        // when
        service.registerExternalUser(userInfo, "ROLE_USER");

        // then
        verify(repository).insertIfDoesNotExist(credential);
        verify(registeredUserCredentialsProducer).send(createdEvent);
    }

    @Test
    @DisplayName("Регистрация внешнего пользователя: пробрасывает ошибку отправки события в Kafka")
    void registerExternalUser_whenProducerFails_shouldPropagateException() {
        // given
        UUID userId = UUID.randomUUID();
        UserInfo userInfo = createUserInfo(userId);
        UserCredential credential = createCredential();
        when(mapper.toUserCredential(true, userInfo)).thenReturn(credential);
        when(passwordEncoder.encode(any(StringBuilder.class))).thenReturn("hash");
        when(repository.existsById(userId)).thenReturn(false);
        doThrow(new KafkaConnectionException("kafka is down", new RuntimeException()))
                .when(registeredUserCredentialsProducer).send(any());

        // when
        assertThatThrownBy(() -> service.registerExternalUser(userInfo, "ROLE_USER"))
                .isInstanceOf(KafkaConnectionException.class)
                .hasMessage("kafka is down");

        // then
        verify(repository).insertIfDoesNotExist(credential);
    }

    @Test
    @DisplayName("Смена активности: обновляет статус сразу для нескольких пользователей")
    void updateActive_whenCollectionProvided_shouldUpdateAllUsers() {
        // given
        List<UUID> userIds = List.of(UUID.randomUUID(), UUID.randomUUID());

        // when
        service.updateActive(userIds, false);

        // then
        verify(repository).updateAllActive(userIds, false);
        verify(repository, never()).updateActive(any(), any());
    }

    @Test
    @DisplayName("Обновление пользователей: сохраняет все учётные записи из коллекции")
    void update_whenMultipleUsersProvided_shouldSaveAllCredentials() {
        // given
        UUID firstUserId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        UserInfo firstUserInfo = createUserInfo(firstUserId);
        UserInfo secondUserInfo = createUserInfo(secondUserId);
        UserCredential firstCredential = createCredential();
        UserCredential secondCredential = createCredential();
        when(repository.findById(firstUserId)).thenReturn(Optional.of(firstCredential));
        when(repository.findById(secondUserId)).thenReturn(Optional.of(secondCredential));

        // when
        service.update(List.of(firstUserInfo, secondUserInfo));

        // then
        verify(mapper).updateUserCredential(firstUserInfo, firstCredential);
        verify(mapper).updateUserCredential(secondUserInfo, secondCredential);
        verify(repository).saveAll(List.of(firstCredential, secondCredential));
    }

    @Test
    @DisplayName("Обновление пользователей: при пустой коллекции сохраняет пустой список")
    void update_whenEmptyCollection_shouldSaveEmptyList() {
        // when
        service.update(List.of());

        // then
        verify(repository).saveAll(List.of());
        verifyNoInteractions(mapper);
    }

    private UserInfo createUserInfo(UUID userId) {
        UserInfo info = new UserInfo();
        info.setUserId(userId);
        info.setFirstName("John");
        info.setLastName("Doe");
        info.setEmail("john@test.com");
        info.setPassword(new StringBuilder("password"));
        return info;
    }

    private UserCredential createCredential() {
        UserCredential credential = new UserCredential();
        credential.setFirstName("John");
        credential.setLastName("Doe");
        credential.setEmail("john@test.com");
        return credential;
    }
}
