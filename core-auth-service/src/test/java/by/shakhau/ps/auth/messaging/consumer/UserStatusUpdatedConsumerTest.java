package by.shakhau.ps.auth.messaging.consumer;

import by.shakhau.ps.auth.service.UserCredentialService;
import by.shakhau.ps.core.messaging.event.UserStatusUpdatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class UserStatusUpdatedConsumerTest {

    @Mock
    private UserCredentialService userCredentialService;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private UserStatusUpdatedConsumer consumer;

    @Test
    void shouldUpdateActiveStatusForUsersWhenConsumed() {
        UUID activeId = UUID.randomUUID();
        UUID inactiveId = UUID.randomUUID();

        UserStatusUpdatedEvent activeEvent = new UserStatusUpdatedEvent(activeId, true);
        UserStatusUpdatedEvent inactiveEvent = new UserStatusUpdatedEvent(inactiveId, false);

        consumer.consume(List.of(activeEvent, inactiveEvent), acknowledgment);

        verify(userCredentialService).updateActive(List.of(activeId), true);
        verify(userCredentialService).updateActive(List.of(inactiveId), false);
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Обновление статусов: при событиях только с active=true обновляет только активных")
    void consume_whenOnlyActiveEvents_shouldUpdateOnlyActiveUsers() {
        // given
        UUID firstActiveId = UUID.randomUUID();
        UUID secondActiveId = UUID.randomUUID();
        List<UserStatusUpdatedEvent> activeEvents = List.of(
                new UserStatusUpdatedEvent(firstActiveId, true),
                new UserStatusUpdatedEvent(secondActiveId, true));

        // when
        consumer.consume(activeEvents, acknowledgment);

        // then
        verify(userCredentialService).updateActive(List.of(firstActiveId, secondActiveId), true);
        verify(userCredentialService, never()).updateActive(anyList(), eq(false));
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Обновление статусов: при событиях только с active=false обновляет только неактивных")
    void consume_whenOnlyInactiveEvents_shouldUpdateOnlyInactiveUsers() {
        // given
        UUID inactiveId = UUID.randomUUID();
        List<UserStatusUpdatedEvent> inactiveEvents =
                List.of(new UserStatusUpdatedEvent(inactiveId, false));

        // when
        consumer.consume(inactiveEvents, acknowledgment);

        // then
        verify(userCredentialService).updateActive(List.of(inactiveId), false);
        verify(userCredentialService, never()).updateActive(anyList(), eq(true));
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Обновление статусов: при пустом списке не вызывает сервис, но подтверждает обработку")
    void consume_whenEmptyList_shouldNotUpdateUsersButAcknowledge() {
        // when
        consumer.consume(List.of(), acknowledgment);

        // then
        verifyNoInteractions(userCredentialService);
        verify(acknowledgment).acknowledge();
    }
}
