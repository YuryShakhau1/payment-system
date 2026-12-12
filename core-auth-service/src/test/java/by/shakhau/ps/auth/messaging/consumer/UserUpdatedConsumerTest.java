package by.shakhau.ps.auth.messaging.consumer;

import by.shakhau.ps.auth.messaging.mapper.UserEventMapper;
import by.shakhau.ps.auth.service.UserCredentialService;
import by.shakhau.ps.core.messaging.event.UserUpdatedEvent;
import by.shakhau.ps.core.service.exception.ResourceNotFoundException;
import by.shakhau.ps.core.service.model.UserInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserUpdatedConsumerTest {

    @Mock
    private UserEventMapper userEventMapper;

    @Mock
    private UserCredentialService userCredentialService;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private UserUpdatedConsumer userUpdatedConsumer;

    @Test
    @DisplayName("Обновление пользователей: маппит все события, обновляет учётные записи и подтверждает обработку")
    void consume_whenEventsProvided_shouldMapEventsUpdateCredentialsAndAcknowledge() {
        // given
        UserUpdatedEvent firstEvent = updatedEvent(UUID.randomUUID());
        UserUpdatedEvent secondEvent = updatedEvent(UUID.randomUUID());
        UserInfo firstUserInfo = userInfo(firstEvent.getUserId());
        UserInfo secondUserInfo = userInfo(secondEvent.getUserId());
        when(userEventMapper.toUserInfo(firstEvent)).thenReturn(firstUserInfo);
        when(userEventMapper.toUserInfo(secondEvent)).thenReturn(secondUserInfo);

        // when
        userUpdatedConsumer.consume(List.of(firstEvent, secondEvent), acknowledgment);

        // then
        verify(userCredentialService).update(List.of(firstUserInfo, secondUserInfo));
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Обновление пользователей: при пустом списке обновляет пустой набор и подтверждает обработку")
    void consume_whenEmptyList_shouldUpdateEmptyCollectionAndAcknowledge() {
        // given
        List<UserUpdatedEvent> emptyEvents = List.of();

        // when
        userUpdatedConsumer.consume(emptyEvents, acknowledgment);

        // then
        verify(userCredentialService).update(List.of());
        verify(acknowledgment).acknowledge();
        verifyNoInteractions(userEventMapper);
    }

    @Test
    @DisplayName("Обновление пользователей: пробрасывает исключение сервиса и не подтверждает обработку")
    void consume_whenServiceThrows_shouldPropagateExceptionAndNotAcknowledge() {
        // given
        UserUpdatedEvent event = updatedEvent(UUID.randomUUID());
        UserInfo userInfo = userInfo(event.getUserId());
        when(userEventMapper.toUserInfo(event)).thenReturn(userInfo);
        doThrow(new ResourceNotFoundException("User not found"))
                .when(userCredentialService).update(any());

        // when
        assertThatThrownBy(() -> userUpdatedConsumer.consume(List.of(event), acknowledgment))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");

        // then
        verify(acknowledgment, never()).acknowledge();
        assertThat(userInfo.getUserId()).isEqualTo(event.getUserId());
    }

    private UserUpdatedEvent updatedEvent(UUID userId) {
        return new UserUpdatedEvent(userId, "John", "Doe", "john@test.com", true);
    }

    private UserInfo userInfo(UUID userId) {
        UserInfo userInfo = new UserInfo();
        userInfo.setUserId(userId);
        return userInfo;
    }
}
