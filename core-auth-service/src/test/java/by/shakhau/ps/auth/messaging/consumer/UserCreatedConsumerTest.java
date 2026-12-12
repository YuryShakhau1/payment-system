package by.shakhau.ps.auth.messaging.consumer;

import by.shakhau.ps.auth.messaging.mapper.UserEventMapper;
import by.shakhau.ps.auth.messaging.producer.CreatedUserCredentialsProducer;
import by.shakhau.ps.auth.service.UserCredentialService;
import by.shakhau.ps.core.messaging.event.UserCreatedEvent;
import by.shakhau.ps.core.messaging.event.UserCredentialsCreatedEvent;
import by.shakhau.ps.core.service.model.UserInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserCreatedConsumerTest {

    @Mock
    private CreatedUserCredentialsProducer createdUserCredentialsProducer;

    @Mock
    private UserEventMapper userEventMapper;

    @Mock
    private UserCredentialService userCredentialService;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private UserCreatedConsumer consumer;

    @Test
    void shouldRegisterUserAndSendSuccessEventWhenConsumed() {
        UUID userId = UUID.randomUUID();
        UserCreatedEvent event = new UserCreatedEvent(
                userId, "John", "Doe", "test@mail.com", null, null, "ROLE_USER"
        );

        UserInfo userInfo = new UserInfo();
        userInfo.setUserId(userId);
        userInfo.setEmail("test@mail.com");

        when(userEventMapper.toUserInfo(event)).thenReturn(userInfo);

        consumer.consume(List.of(event), acknowledgment);

        verify(userCredentialService).registerUser(userInfo, "ROLE_USER");
        verify(createdUserCredentialsProducer).send(any(UserCredentialsCreatedEvent.class));
        verify(acknowledgment).acknowledge();
    }

    @Test
    void shouldSendFailureEventWhenRegistrationThrowsException() {
        UUID userId = UUID.randomUUID();
        UserCreatedEvent event = new UserCreatedEvent(
                userId, "John", "Doe", "test@mail.com", null, null, "ROLE_USER"
        );

        UserInfo userInfo = new UserInfo();
        userInfo.setUserId(userId);
        userInfo.setEmail("test@mail.com");

        when(userEventMapper.toUserInfo(event)).thenReturn(userInfo);
        doThrow(new RuntimeException("DB error")).when(userCredentialService).registerUser(userInfo, "ROLE_USER");

        consumer.consume(List.of(event), acknowledgment);

        verify(userCredentialService).registerUser(userInfo, "ROLE_USER");
        verify(createdUserCredentialsProducer).send(any(UserCredentialsCreatedEvent.class));
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Создание пользователя: помечает пароль неактивным перед регистрацией")
    void consume_whenEventProvided_shouldMarkPasswordInactiveBeforeRegistration() {
        // given
        UUID userId = UUID.randomUUID();
        UserCreatedEvent event = userCreatedEvent(userId);
        UserInfo userInfo = new UserInfo();
        userInfo.setUserId(userId);
        userInfo.setPasswordActive(true);
        when(userEventMapper.toUserInfo(event)).thenReturn(userInfo);

        // when
        consumer.consume(List.of(event), acknowledgment);

        // then
        assertThat(userInfo.getPasswordActive()).isFalse();
        verify(userCredentialService).registerUser(userInfo, "ROLE_USER");
    }

    @Test
    @DisplayName("Создание пользователя: отправляет событие с флагом успеха после регистрации")
    void consume_whenRegistrationSucceeds_shouldSendCreatedEvent() {
        // given
        UUID userId = UUID.randomUUID();
        UserCreatedEvent event = userCreatedEvent(userId);
        UserInfo userInfo = new UserInfo();
        userInfo.setUserId(userId);
        when(userEventMapper.toUserInfo(event)).thenReturn(userInfo);
        ArgumentCaptor<UserCredentialsCreatedEvent> eventCaptor =
                ArgumentCaptor.forClass(UserCredentialsCreatedEvent.class);

        consumer.consume(List.of(event), acknowledgment);

        verify(createdUserCredentialsProducer).send(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getUserId()).isEqualTo(userId);
        assertThat(eventCaptor.getValue().isCreated()).isTrue();
    }

    @Test
    @DisplayName("Создание пользователя: при ошибке первого события продолжает обработку следующего")
    void consume_whenFirstRegistrationFails_shouldContinueWithNextEvent() {
        // given
        UUID firstUserId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        UserCreatedEvent firstEvent = userCreatedEvent(firstUserId);
        UserCreatedEvent secondEvent = userCreatedEvent(secondUserId);
        UserInfo firstUserInfo = new UserInfo();
        firstUserInfo.setUserId(firstUserId);
        UserInfo secondUserInfo = new UserInfo();
        secondUserInfo.setUserId(secondUserId);
        when(userEventMapper.toUserInfo(firstEvent)).thenReturn(firstUserInfo);
        when(userEventMapper.toUserInfo(secondEvent)).thenReturn(secondUserInfo);
        doThrow(new RuntimeException("DB error"))
                .when(userCredentialService).registerUser(firstUserInfo, "ROLE_USER");
        ArgumentCaptor<UserCredentialsCreatedEvent> eventCaptor =
                ArgumentCaptor.forClass(UserCredentialsCreatedEvent.class);

        // when
        consumer.consume(List.of(firstEvent, secondEvent), acknowledgment);

        // then
        verify(userCredentialService).registerUser(secondUserInfo, "ROLE_USER");
        verify(createdUserCredentialsProducer, times(2)).send(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues())
                .extracting(UserCredentialsCreatedEvent::isCreated)
                .containsExactly(false, true);
    }

    @Test
    @DisplayName("Создание пользователя: при пустом списке подтверждает обработку без публикации")
    void consume_whenEmptyList_shouldAcknowledgeWithoutInteractions() {
        // when
        consumer.consume(List.of(), acknowledgment);

        // then
        verifyNoInteractions(userEventMapper, userCredentialService, createdUserCredentialsProducer);
        verify(acknowledgment).acknowledge();
    }

    private UserCreatedEvent userCreatedEvent(UUID userId) {
        return new UserCreatedEvent(
                userId, "John", "Doe", "test@mail.com", null, null, "ROLE_USER");
    }
}
